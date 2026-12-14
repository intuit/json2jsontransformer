package com.intuit.json2jsontransformer.utils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.BooleanUtils;

import java.util.Locale;

@Slf4j
public class ProcessorUtils {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    private ProcessorUtils() {}

    /**
     * Converts the string {@code "true"} / {@code "false"} (case-insensitive) to a {@link Boolean}.
     * Returns {@code null} for any other value (including {@code null} input). Whitespace is not trimmed.
     */
    public static Boolean convertStringToBoolean(String input) {
        // Lower-casing (not equalsIgnoreCase) so non-ASCII look-alikes such as "falſe" do not match.
        try {
            return BooleanUtils.toBoolean(input == null ? null : input.toLowerCase(Locale.ROOT), "true", "false");
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Converts any object to its string representation.
     * <ul>
     *   <li>Strings, Numbers, and Booleans are converted via {@link Object#toString()}</li>
     *   <li>All other types (Maps, Lists, etc.) are serialized to a JSON string</li>
     *   <li>{@code null} returns {@code null}</li>
     * </ul>
     */
    public static String getValueString(Object value) {
        if (value == null) {
            return null;
        } else if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value.toString();
        } else {
            try {
                return objectMapper.writeValueAsString(value);
            } catch (JsonProcessingException e) {
                log.warn("Failed to serialize value to string; type={}", value.getClass().getSimpleName());
                return null;
            }
        }
    }
}
