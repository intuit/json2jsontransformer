package com.intuit.json2jsontransformer.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * A single mapping within a {@link TargetSchema}: reads values from {@code json_paths},
 * optionally transforms them, and writes the result to {@code target_field} in the output.
 */
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class SchemaMapping implements Serializable {

    /**
     * Dot-notation path for the output field.
     * Supports nesting, e.g. {@code "address.city"}.
     * If omitted the value is added directly (useful for array elements without wrapping).
     */
    @JsonProperty("target_field")
    private String targetField;

    /** JSONPath expressions evaluated against the input document. */
    @JsonProperty("json_paths")
    private List<String> jsonPaths;

    /** Fully-qualified class name of a {@link com.intuit.json2jsontransformer.transform.Transformation} implementation. */
    @JsonProperty("transformation_class")
    private String transformationClass;

    /** Fallbacks tried in order when this mapping produces no value. */
    private List<FallbackConfig> fallbacks;

    /** Override the schema type for this specific mapping (e.g. {@code "boolean"} inside an object). */
    private String type;

    /**
     * Object mappings only. When {@code true} and the value is an object, its keys are merged into the
     * field's object as is, with no nesting; {@code target_field} is not used. A value that is not an
     * object counts as no value. On a key clash the later mapping wins. Default {@code false}.
     */
    @JsonProperty("merge_object")
    private boolean mergeObject;

    /** Arbitrary key/value arguments forwarded to the transformation. */
    @JsonProperty("sys_args")
    private Map<String, Object> sysArgs;
}
