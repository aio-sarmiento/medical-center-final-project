package com.medicalcenter.web;

import com.medicalcenter.app.ErrorHandler;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A small web front end on Java's built-in HTTP server (no framework). It plays the role Spring MVC
 * would: it routes each request to a page method, keeps a login session in a cookie, and sends every
 * error through the same ErrorHandler the console uses. Pages only call services; no rule lives here.
 *
 * ponytail: one request at a time (the server's default single thread), so the in-memory repositories
 * need no locking. A multi-user deployment would move to Spring Boot with a database.
 */
public class WebServer {

    private static final Logger log = LoggerFactory.getLogger(WebServer.class);
    private static final String COOKIE = "MCSESSION";
    private static final SecureRandom RANDOM = new SecureRandom();

    /** What a page method receives. */
    public record Request(String method, String path, Map<String, String> query, Map<String, String> form,
                          Session session, Matcher match) {

        public User user() {
            return session.user;
        }

        /** A form field, or else a query parameter, trimmed; "" when absent. */
        public String param(String name) {
            String value = form.getOrDefault(name, query.get(name));
            return value == null ? "" : value.trim();
        }

        public String group(int i) {
            return match.group(i);
        }

        /** Pages that only some roles may see call this first; it raises the usual 403. */
        public void requireRole(String what, UserRole... roles) {
            if (!Arrays.asList(roles).contains(user().getRole())) {
                throw new UnauthorizedActionException(user().getFullName() + " (" + user().getRole()
                        + ") is not allowed to " + what + ".");
            }
        }
    }

    /** What a page method returns: a page, a redirect or a file. */
    public record Response(int status, String contentType, byte[] body, String location, String filename) {

        public static Response html(String page) {
            return html(200, page);
        }

        public static Response html(int status, String page) {
            return new Response(status, "text/html; charset=utf-8", page.getBytes(StandardCharsets.UTF_8), null, null);
        }

        public static Response redirect(String location) {
            return new Response(303, null, new byte[0], location, null);
        }

        public static Response download(String filename, String contentType, String text) {
            return new Response(200, contentType, text.getBytes(StandardCharsets.UTF_8), null, filename);
        }
    }

    /** One browser's login, plus a one-time message shown on the next page ("Booked APT-0005"). */
    public static class Session {
        User user;
        String flash;
        boolean flashIsError;

        public void flash(String message) {
            flash = message;
            flashIsError = false;
        }

        String takeFlash() {
            String message = flash;
            flash = null;
            return message;
        }
    }

    @FunctionalInterface
    public interface Handler {
        Response handle(Request request);
    }

    private record Route(String method, Pattern pattern, Handler handler) {
    }

    private final List<Route> routes = new ArrayList<>();
    private final Map<String, Session> sessions = new HashMap<>();
    private final ErrorHandler errorHandler;
    private final HttpServer server;

    public WebServer(ErrorHandler errorHandler, int port) throws IOException {
        this.errorHandler = errorHandler;
        // Loopback only: the app is reachable from this computer, not from the network.
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/", this::handle);
    }

    public void get(String regex, Handler handler) {
        routes.add(new Route("GET", Pattern.compile(regex), handler));
    }

    public void post(String regex, Handler handler) {
        routes.add(new Route("POST", Pattern.compile(regex), handler));
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int port() {
        return server.getAddress().getPort();
    }

    // ------------------------------------------------------------------ request handling

    private void handle(HttpExchange exchange) {
        try (exchange) {
            Response response = respond(exchange);
            send(exchange, response);
        } catch (IOException e) {
            log.error("Could not answer {}", exchange.getRequestURI(), e);
        }
    }

    private Response respond(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        if (path.startsWith("/static/")) {
            return staticFile(path.substring("/static/".length()));
        }
        Session session = session(exchange);
        Map<String, String> query = parse(exchange.getRequestURI().getRawQuery());
        Map<String, String> form = method.equals("POST")
                ? parse(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8))
                : Map.of();
        if (session.user == null && !path.equals("/login")) {
            return Response.redirect("/login");
        }
        for (Route route : routes) {
            Matcher matcher = route.pattern.matcher(path);
            if (route.method.equals(method) && matcher.matches()) {
                Request request = new Request(method, path, query, form, session, matcher);
                try {
                    return route.handler.handle(request);
                } catch (RuntimeException e) {
                    // The central error handler: the same ErrorResponse as the console, shown as a page or a message.
                    ErrorHandler.ErrorResponse error = errorHandler.handle(e, method + " " + path);
                    if (method.equals("POST")) {
                        session.flash = error.message();
                        session.flashIsError = true;
                        return Response.redirect(safeBack(request.param("back"), path));
                    }
                    return Response.html(error.status(), Html.errorPage(request, error));
                }
            }
        }
        Request request = new Request(method, path, query, form, session, null);
        return Response.html(404, Html.errorPage(request, new ErrorHandler.ErrorResponse(null, 404, "Not Found",
                "There is no page at " + path + ".", path)));
    }

    /** Only same-site paths are accepted as a place to return to, never another website. */
    static String safeBack(String back, String fallback) {
        return back != null && back.startsWith("/") && !back.startsWith("//") ? back : fallback;
    }

    private Session session(HttpExchange exchange) {
        String token = cookie(exchange);
        Session session = token == null ? null : sessions.get(token);
        if (session == null) {
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            session = new Session();
            sessions.put(token, session);
            // HttpOnly: scripts cannot read it. SameSite=Strict: other sites cannot post forms with it.
            exchange.getResponseHeaders().add("Set-Cookie", COOKIE + "=" + token + "; Path=/; HttpOnly; SameSite=Strict");
        }
        return session;
    }

    private static String cookie(HttpExchange exchange) {
        for (String header : exchange.getRequestHeaders().getOrDefault("Cookie", List.of())) {
            for (String part : header.split(";")) {
                String[] pair = part.trim().split("=", 2);
                if (pair.length == 2 && pair[0].equals(COOKIE)) {
                    return pair[1];
                }
            }
        }
        return null;
    }

    /** Decodes "a=1&b=two+words" into a map. Used for query strings and form bodies. */
    static Map<String, String> parse(String encoded) {
        Map<String, String> values = new LinkedHashMap<>();
        if (encoded == null || encoded.isEmpty()) {
            return values;
        }
        for (String pair : encoded.split("&")) {
            String[] kv = pair.split("=", 2);
            String key = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            values.put(key, kv.length == 2 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "");
        }
        return values;
    }

    private Response staticFile(String name) throws IOException {
        if (name.contains("..")) {
            return Response.html(404, "Not found");
        }
        try (InputStream in = WebServer.class.getResourceAsStream("/static/" + name)) {
            if (in == null) {
                return Response.html(404, "Not found");
            }
            String type = name.endsWith(".css") ? "text/css; charset=utf-8"
                    : name.endsWith(".woff2") ? "font/woff2"
                    : name.endsWith(".svg") ? "image/svg+xml"
                    : "text/plain; charset=utf-8";
            return new Response(200, type, in.readAllBytes(), null, null);
        }
    }

    private static void send(HttpExchange exchange, Response response) throws IOException {
        var headers = exchange.getResponseHeaders();
        if (response.location() != null) {
            headers.add("Location", response.location());
        }
        if (response.contentType() != null) {
            headers.add("Content-Type", response.contentType());
            headers.add("X-Content-Type-Options", "nosniff");
        }
        if (response.filename() != null) {
            headers.add("Content-Disposition", "attachment; filename=\"" + response.filename() + "\"");
        }
        if (response.contentType() != null && response.contentType().startsWith("text/html")) {
            headers.add("Cache-Control", "no-store");
        }
        byte[] body = response.body();
        exchange.sendResponseHeaders(response.status(), body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
    }

    /** Called by the logout page. */
    void logout(Session session) {
        session.user = null;
        sessions.values().remove(session);
    }

    void login(Session session, User user) {
        session.user = user;
    }
}
