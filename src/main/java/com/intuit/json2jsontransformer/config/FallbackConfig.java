package com.intuit.json2jsontransformer.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * Defines a fallback strategy tried when the primary mapping produces no value.
 * Multiple fallbacks are tried in order; the first non-null result wins.
 */
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class FallbackConfig implements Serializable {

    /** JSONPath expressions to evaluate. */
    @JsonProperty("json_paths")
    private List<String> jsonPaths;

    /** Fully-qualified class name of a {@link com.intuit.json2jsontransformer.transform.Transformation} implementation. */
    @JsonProperty("transformation_class")
    private String transformationClass;

    /** Optional key/value arguments forwarded to the transformation. */
    @JsonProperty("sys_args")
    private Map<String, Object> sysArgs;
}
