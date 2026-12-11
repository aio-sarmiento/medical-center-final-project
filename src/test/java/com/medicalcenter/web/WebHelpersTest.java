package com.medicalcenter.web;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The web layer's own logic: decoding forms, escaping text, refusing off-site redirects, drawing the money track. */
class WebHelpersTest {

    @Test
    void parse_decodesFormFieldsWithSpacesAndSymbols() {
        Map<String, String> form = WebServer.parse("firstName=Emma&notes=No+allergies+%26+fit&amount=180.50");

        assertEquals("Emma", form.get("firstName"));
        assertEquals("No allergies & fit", form.get("notes"));
        assertEquals("180.50", form.get("amount"));
    }

    @Test
    void esc_turnsMarkupIntoText_soNothingTypedIntoAFormCanRun() {
        assertEquals("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;", Html.esc("<script>alert('x')</script>"));
    }

    @Test
    void safeBack_acceptsOnlyPathsOnThisSite() {
        assertEquals("/patients/PAT-0001", WebServer.safeBack("/patients/PAT-0001", "/"));
        assertEquals("/", WebServer.safeBack("//evil.example/steal", "/"));
        assertEquals("/", WebServer.safeBack("https://evil.example", "/"));
    }

    @Test
    void track_fillsTheTrueRatio_andTurnsNegativeOverTheLimit() {
        assertTrue(Html.track(new BigDecimal("300"), new BigDecimal("500")).contains("width:60.0%"));
        assertTrue(Html.track(new BigDecimal("600"), new BigDecimal("500")).contains("track-bar over"));
    }
}
