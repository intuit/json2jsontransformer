package com.intuit.json2jsontransformer.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * Describes the expected output type and how to produce it from the input JSON.
 *
 * <p>Supported types: {@code "string"}, {@code "array"}, {@code "object"},
 * {@code "boolean"}, {@code "integer"}.
 */
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class TargetSchema implements Serializable {

    /**
     * Output type. One of: {@code string}, {@code array}, {@code object},
     * {@code boolean}, {@code integer}.
     */
    private String type;

    /** One or more mappings that contribute to the output value. */
    private List<SchemaMapping> mappings;

    /**
     * Value returned when all mappings and fallbacks produce {@code null}.
     * For {@code boolean} use {@code "true"} / {@code "false"}.
     * For {@code object} provide a JSON string.
     */
    @JsonProperty("default_value")
    private String defaultValue;
}
