package ua.edu.ukma.candidai.assessment.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Converter
public class StringListJsonConverter implements AttributeConverter<List<String>, String> {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();
    private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {
    };
    private static final String EMPTY_JSON_ARRAY = "[]";

    @Override
    public String convertToDatabaseColumn(List<String> attribute) {
        if (attribute == null || attribute.isEmpty()) {
            return EMPTY_JSON_ARRAY;
        }
        try {
            return JSON_MAPPER.writeValueAsString(attribute);
        } catch (Exception ex) {
            // Fall back to empty JSON array so corrupt or non-serializable lists do not break writes.
            log.warn("Failed to serialize string list to JSON, storing empty array: {}", ex.getMessage());
            return EMPTY_JSON_ARRAY;
        }
    }

    @Override
    public List<String> convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return List.of();
        }
        try {
            List<String> parsed = JSON_MAPPER.readValue(dbData, STRING_LIST_TYPE);
            return parsed != null ? List.copyOf(parsed) : List.of();
        } catch (Exception ex) {
            // Return empty list on malformed legacy JSON rather than failing entity hydration.
            log.warn("Failed to deserialize JSON array from database column: {}", ex.getMessage());
            return List.of();
        }
    }
}
