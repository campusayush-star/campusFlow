package com.campusflow.common.util;

import org.postgresql.util.PGobject;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.sql.SQLException;

/** Small helper for jsonb columns. */
@Component
public class Json {
    private final ObjectMapper mapper;

    public Json(ObjectMapper mapper) { this.mapper = mapper; }

    public PGobject jsonb(Object value) {
        try {
            PGobject o = new PGobject();
            o.setType("jsonb");
            o.setValue(value == null ? null : (value instanceof String s ? s : mapper.writeValueAsString(value)));
            return o;
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    public String write(Object value) { return mapper.writeValueAsString(value); }

    public JsonNode tree(String json) { return json == null ? mapper.nullNode() : mapper.readTree(json); }

    public <T> T read(String json, TypeReference<T> type) { return mapper.readValue(json, type); }

    public <T> T read(String json, Class<T> type) { return mapper.readValue(json, type); }

    public ObjectMapper mapper() { return mapper; }
}
