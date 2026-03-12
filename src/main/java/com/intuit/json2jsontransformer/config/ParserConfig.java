package com.intuit.json2jsontransformer.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Configuration for a single output field: its name, whether it is required,
 * and the schema that defines how to extract and transform the value.
 */
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ParserConfig implements Serializable {

    /** The output field name written to the transformed JSON. */
    @JsonProperty("field_name")
    private String fieldName;

    /**
     * When {@code true}, a {@link com.intuit.json2jsontransformer.exceptions.MissingFieldsException}
     * is thrown if this field resolves to {@code null}.
     */
    @JsonProperty("is_mandatory")
    private boolean isMandatory;

    /** How to extract and transform the value from the input document. */
    @JsonProperty("target_schema")
    private TargetSchema targetSchema;
}
