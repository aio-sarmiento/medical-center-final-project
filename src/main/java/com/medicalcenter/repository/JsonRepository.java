package com.medicalcenter.repository;

import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.medicalcenter.exception.DataStorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Stores entities in a Map keyed by ID, in insertion order, and mirrors that Map to a JSON file
 * so the data survives a restart. The file is read once when the repository is created and
 * rewritten after every save or delete. Services never see the file: they only call save/find.
 * <p>
 * Created without a file, the repository is memory only (used by tests).
 */
public abstract class JsonRepository<T> {

    private static final Logger log = LoggerFactory.getLogger(JsonRepository.class);

    private final Map<String, T> store = new LinkedHashMap<>();
    private final Type listType;
    private final Path file;

    /**
     * @param type the entity class, so Gson knows what to rebuild from the file
     * @param file the JSON file to load and save, or null to keep the data in memory only
     */
    protected JsonRepository(Class<T> type, Path file) {
        this.listType = TypeToken.getParameterized(List.class, type).getType();
        this.file = file;
        load();
    }

    /** How to read the ID of an entity. Each concrete repository answers this. */
    protected abstract String idOf(T entity);

    public synchronized T save(T entity) {
        store.put(idOf(entity), entity);
        writeFile();
        return entity;
    }

    public synchronized Optional<T> findById(String id) {
        return Optional.ofNullable(store.get(id));
    }

    public synchronized List<T> findAll() {
        return List.copyOf(store.values());
    }

    public synchronized void deleteById(String id) {
        if (store.remove(id) != null) {
            writeFile();
        }
    }

    public synchronized long count() {
        return store.size();
    }

    /** Every stored ID, so the IdGenerator can continue numbering after a restart. */
    public synchronized Set<String> ids() {
        return Set.copyOf(store.keySet());
    }

    private void load() {
        if (file == null || !Files.exists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            List<T> entities = JsonFiles.GSON.fromJson(reader, listType);
            if (entities != null) {
                entities.forEach(e -> store.put(idOf(e), e));
            }
        } catch (IOException | JsonParseException e) {
            log.error("Could not read {}", file.toAbsolutePath(), e);
            throw new DataStorageException("Could not read " + file.toAbsolutePath()
                    + ": the file is damaged or is not saved data from this program.");
        }
    }

    /** Writes to a temporary file first, then swaps it in, so a crash mid-write never leaves half a file. */
    private void writeFile() {
        if (file == null) {
            return;
        }
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temp)) {
                JsonFiles.GSON.toJson(List.copyOf(store.values()), listType, writer);
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.error("Could not save {}", file.toAbsolutePath(), e);
            throw new DataStorageException("Could not save " + file.toAbsolutePath()
                    + ". Check that the folder exists and is not read-only.");
        }
    }
}
