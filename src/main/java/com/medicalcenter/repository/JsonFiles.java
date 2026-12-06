package com.medicalcenter.repository;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializer;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import com.medicalcenter.model.ClinicalRecord;
import com.medicalcenter.model.DentalRecord;
import com.medicalcenter.model.PodiatryRecord;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.function.Function;

/**
 * The one Gson setup every repository shares. Gson writes each object's fields as JSON and reads them back.
 * It needs help with two things:
 * <ul>
 *   <li>dates: written as text such as "2026-11-20" and "2026-11-20T10:30";</li>
 *   <li>ClinicalRecord is abstract: a "kind" field ("DentalRecord" or "PodiatryRecord") says which subclass to rebuild.</li>
 * </ul>
 * A new specialty only needs one more line in {@link #RECORD_KINDS}.
 */
final class JsonFiles {

    private static final String KIND = "kind";

    private static final Map<String, Class<? extends ClinicalRecord>> RECORD_KINDS = Map.of(
            DentalRecord.class.getSimpleName(), DentalRecord.class,
            PodiatryRecord.class.getSimpleName(), PodiatryRecord.class);

    static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .registerTypeAdapter(LocalDate.class, textAdapter(LocalDate::parse))
            .registerTypeAdapter(LocalDateTime.class, textAdapter(LocalDateTime::parse))
            .registerTypeAdapter(ClinicalRecord.class, (JsonSerializer<ClinicalRecord>) (record, type, context) -> {
                JsonObject json = context.serialize(record, record.getClass()).getAsJsonObject();
                json.addProperty(KIND, record.getClass().getSimpleName());
                return json;
            })
            .registerTypeAdapter(ClinicalRecord.class, (JsonDeserializer<ClinicalRecord>) (json, type, context) -> {
                JsonObject object = json.getAsJsonObject();
                JsonElement kind = object.remove(KIND);
                Class<? extends ClinicalRecord> recordClass = kind == null ? null : RECORD_KINDS.get(kind.getAsString());
                if (recordClass == null) {
                    throw new JsonParseException("Unknown clinical record kind: " + kind);
                }
                return context.deserialize(object, recordClass);
            })
            .create();

    private JsonFiles() {
    }

    /** Stores a value as its toString() text and rebuilds it with the given parse method. */
    private static <V> TypeAdapter<V> textAdapter(Function<String, V> parse) {
        return new TypeAdapter<>() {
            @Override
            public void write(JsonWriter out, V value) throws IOException {
                if (value == null) {
                    out.nullValue();
                } else {
                    out.value(value.toString());
                }
            }

            @Override
            public V read(JsonReader in) throws IOException {
                if (in.peek() == JsonToken.NULL) {
                    in.nextNull();
                    return null;
                }
                return parse.apply(in.nextString());
            }
        };
    }
}
