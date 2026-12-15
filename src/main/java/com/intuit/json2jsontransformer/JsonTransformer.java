package com.intuit.json2jsontransformer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import com.intuit.json2jsontransformer.config.FallbackConfig;
import com.intuit.json2jsontransformer.config.JsonTransformerConfig;
import com.intuit.json2jsontransformer.config.ParserConfig;
import com.intuit.json2jsontransformer.config.SchemaMapping;
import com.intuit.json2jsontransformer.config.TargetSchema;
import com.intuit.json2jsontransformer.exceptions.MissingFieldsException;
import com.intuit.json2jsontransformer.transform.Transformation;
import com.intuit.json2jsontransformer.transformations.JsonSchemaLoader;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.intuit.json2jsontransformer.utils.ProcessorUtils.convertStringToBoolean;

/**
 * Config-driven JSON-to-JSON transformer.
 *
 * <p>Reads transformation rules from JSON config files placed under
 * {@code src/main/resources/config/<configType>/}. Each subdirectory name
 * becomes a named config type that can be selected at runtime.
 *
 * <h2>Usage</h2>
 * <pre>{@code
 * JsonTransformer transformer = new JsonTransformer(new JsonSchemaLoader());
 *
 * // Single config type
 * String output = transformer.transformJson(inputJson, "default");
 *
 * // Multiple config types (e.g., two webhook formats)
 * String alphaOutput = transformer.transformJson(alphaJson, "provider-alpha");
 * String betaOutput  = transformer.transformJson(betaJson,  "provider-beta");
 * }</pre>
 *
 * <p>Throws {@link MissingFieldsException} when any field marked
 * {@code is_mandatory: true} in the config cannot be resolved.
 */
@Slf4j
@Getter
public class JsonTransformer {

    private ObjectMapper mapper;
    private Map<String, List<JsonTransformerConfig>> configsMap;
    private JsonSchemaLoader jsonSchemaLoader;

    public JsonTransformer(JsonSchemaLoader jsonSchemaLoader) {
        this.jsonSchemaLoader = jsonSchemaLoader;
        this.mapper = new ObjectMapper();
        this.configsMap = jsonSchemaLoader.getConfigsMap();
        // Allow unescaped control characters for more lenient JSON parsing
        this.mapper.configure(JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS.mappedFeature(), true);
    }

    // ── Public API ───────────────────────────────────────────────────────────

    /**
     * Transforms {@code inputJson} using the named config type.
     *
     * @param inputJson  the raw input JSON string
     * @param configType the name of the config subdirectory to use (e.g. {@code "default"})
     * @return the transformed JSON string
     * @throws IOException             if the input JSON cannot be parsed
     * @throws MissingFieldsException  if a mandatory field is absent from the input
     * @throws IllegalArgumentException if {@code configType} is not loaded
     */
    public String transformJson(String inputJson, String configType) throws IOException {
        List<JsonTransformerConfig> configs = this.configsMap.get(configType);
        if (configs == null) {
            throw new IllegalArgumentException(
                    "No config loaded for configType='" + configType + "'. Available: " + this.configsMap.keySet());
        }

        DocumentContext inputContext = JsonPath.parse(inputJson);
        Map<String, Object> resultMap = new LinkedHashMap<>();
        List<String> missingMandatoryFields = new ArrayList<>();

        for (JsonTransformerConfig config : configs) {
            log.debug("Applying config: {}", config);
            try {
                for (ParserConfig parserConfig : config.getParserConfigs()) {
                    String fieldName = parserConfig.getFieldName();
                    boolean isMandatory = parserConfig.isMandatory();
                    TargetSchema targetSchema = parserConfig.getTargetSchema();
                    Object value = null;

                    if (targetSchema != null) {
                        value = handleTargetSchema(inputContext, targetSchema, fieldName);
                    }

                    if (isMandatory && value == null) {
                        missingMandatoryFields.add(fieldName);
                        log.error("Mandatory field '{}' is missing from the input JSON.", fieldName);
                    }

                    if (value != null) {
                        resultMap.put(fieldName, value);
                    }
                    log.debug("Field '{}' resolved; valueIsNull={}", fieldName, value == null);
                }
            } catch (Exception e) {
                log.warn("Error processing config; exception={}", e.getClass().getSimpleName());
            }
        }

        if (!missingMandatoryFields.isEmpty()) {
            throw new MissingFieldsException(missingMandatoryFields);
        }

        return mapper.writeValueAsString(resultMap);
    }

    /**
     * Convenience overload that uses the only loaded config type.
     * Throws {@link IllegalStateException} when zero or more than one config type is loaded.
     */
    public String transformJson(String inputJson) throws IOException {
        if (configsMap.isEmpty()) {
            throw new IllegalStateException("No config types are loaded.");
        }
        if (configsMap.size() == 1) {
            return transformJson(inputJson, configsMap.keySet().iterator().next());
        }
        throw new IllegalStateException(
                "Multiple config types loaded; please specify one explicitly. Available: " + configsMap.keySet());
    }

    /**
     * Reads a JSON file from {@code inputPath}, transforms it with the given config type,
     * and returns the result string. Useful for local testing.
     */
    public String transformJsonLocal(String inputPath, String configType) throws IOException {
        String inputJson = new String(Files.readAllBytes(Paths.get(inputPath)));
        return transformJson(inputJson, configType);
    }

    // ── Entry point for quick local testing ─────────────────────────────────

    public static void main(String[] args) throws Exception {
        JsonTransformer transformer = new JsonTransformer(new JsonSchemaLoader());
        String result = transformer.transformJsonLocal(
                "./src/test/resources/payloads/payload_all_fields.json", "default");
        log.info("Transformed JSON: {}", result);
    }

    // ── Schema dispatch ──────────────────────────────────────────────────────

    private Object handleTargetSchema(DocumentContext inputContext, TargetSchema targetSchema, String fieldName) {
        switch (targetSchema.getType()) {
            case "array":   return handleArraySchema(inputContext, targetSchema, fieldName);
            case "object":  return handleObjectSchema(inputContext, targetSchema, fieldName);
            case "boolean": return handleBooleanSchema(inputContext, targetSchema, fieldName);
            case "integer": return handleIntegerSchema(inputContext, targetSchema, fieldName);
            default:        return handlePrimitiveSchema(inputContext, targetSchema, fieldName);
        }
    }

    // ── Integer schema ───────────────────────────────────────────────────────

    private Object handleIntegerSchema(DocumentContext inputContext, TargetSchema targetSchema, String fieldName) {
        Integer defaultValue = targetSchema.getDefaultValue() != null
                ? Integer.parseInt(targetSchema.getDefaultValue()) : null;

        for (SchemaMapping mapping : targetSchema.getMappings()) {
            if (mapping.getTransformationClass() != null) {
                // The class owns this mapping: its typed result replaces the plain path read.
                Object classResult = executeTransformation(inputContext, mapping, mapping.getJsonPaths());
                Integer typed = coerceToInteger(classResult, fieldName);
                if (typed != null) {
                    return typed;
                }
                if (classResult != null) {
                    log.warn("Transformation result cannot be used as integer; class='{}', field={}", mapping.getTransformationClass(), fieldName);
                }
                continue;
            }
            for (String jsonPath : mapping.getJsonPaths()) {
                try {
                    Object readValue = inputContext.read(jsonPath);
                    if (readValue instanceof Integer) {
                        return readValue;
                    } else if (readValue instanceof Long) {
                        return longToInt((Long) readValue, fieldName);
                    } else if (readValue instanceof String) {
                        return Integer.parseInt((String) readValue);
                    }
                } catch (PathNotFoundException e) {
                    log.warn("Path not found: {}; field={}", jsonPath, fieldName);
                } catch (NumberFormatException e) {
                    log.warn("Cannot parse integer from path={}; field={}", jsonPath, fieldName);
                } catch (Exception e) {
                    log.warn("Error reading path={} for field={}; exception={}", jsonPath, fieldName, e.getClass().getSimpleName());
                }
            }
        }
        return defaultValue;
    }

    // ── Boolean schema ───────────────────────────────────────────────────────

    private Object handleBooleanSchema(DocumentContext inputContext, TargetSchema targetSchema, String fieldName) {
        Boolean result = convertStringToBoolean(targetSchema.getDefaultValue());
        for (SchemaMapping mapping : targetSchema.getMappings()) {
            if (mapping.getTransformationClass() != null) {
                // The class owns this mapping: its typed result replaces the plain path read.
                Object classResult = executeTransformation(inputContext, mapping, mapping.getJsonPaths());
                Boolean typed = coerceToBoolean(classResult);
                if (typed != null) {
                    return typed;
                }
                if (classResult != null) {
                    log.warn("Transformation result cannot be used as boolean; class='{}', field={}", mapping.getTransformationClass(), fieldName);
                }
                continue;
            }
            for (String jsonPath : mapping.getJsonPaths()) {
                try {
                    Object readValue = inputContext.read(jsonPath);
                    if (readValue instanceof Boolean) {
                        return (Boolean) readValue;
                    } else if (readValue instanceof String) {
                        return convertStringToBoolean((String) readValue);
                    }
                } catch (PathNotFoundException e) {
                    log.warn("Path not found: {}; field={}", jsonPath, fieldName);
                } catch (Exception e) {
                    log.warn("Error reading path={}; exception={}", jsonPath, e.getClass().getSimpleName());
                }
            }
        }
        return result;
    }

    private int longToInt(long longVal, String fieldName) {
        if (longVal < Integer.MIN_VALUE || longVal > Integer.MAX_VALUE) {
            log.warn("Long value {} overflows int range for field='{}'; value will be clamped", longVal, fieldName);
        }
        return (int) longVal;
    }

    /**
     * Coerces a transformation result to an Integer using the same rules as a plain path read:
     * Integer and Long are accepted, numeric Strings are parsed, anything else yields {@code null}.
     */
    private Integer coerceToInteger(Object value, String fieldName) {
        if (value instanceof Integer) {
            return (Integer) value;
        } else if (value instanceof Long) {
            return longToInt((Long) value, fieldName);
        } else if (value instanceof String) {
            try {
                return Integer.parseInt((String) value);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * Coerces a transformation result to a Boolean using the same rules as a plain path read:
     * Boolean is accepted, the Strings "true"/"false" are converted, anything else yields {@code null}.
     */
    private Boolean coerceToBoolean(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        } else if (value instanceof String) {
            return convertStringToBoolean((String) value);
        }
        return null;
    }

    // ── Array schema ─────────────────────────────────────────────────────────

    private Object handleArraySchema(DocumentContext inputContext, TargetSchema targetSchema, String fieldName) {
        List<Object> arrayResults = new ArrayList<>();
        List<SchemaMapping> mappings = targetSchema.getMappings();
        Map<String, List<Object>> tempResults = new HashMap<>();
        List<Object> valuesWithoutTargetField = new ArrayList<>();

        for (SchemaMapping mapping : mappings) {
            Object transformedValue;

            if (mapping.getTransformationClass() != null) {
                transformedValue = executeTransformation(inputContext, mapping, mapping.getJsonPaths());
            } else {
                List<Object> extracted = extractValues(inputContext, mapping.getJsonPaths());
                transformedValue = extracted.isEmpty() ? null : extracted;
            }

            if (transformedValue == null) {
                transformedValue = handleFallbacksForArray(inputContext, mapping.getFallbacks(), fieldName);
            }

            if (transformedValue instanceof List) {
                for (Object value : (List<?>) transformedValue) {
                    if (mapping.getTargetField() != null && !mapping.getTargetField().isEmpty()) {
                        tempResults.computeIfAbsent(mapping.getTargetField(), k -> new ArrayList<>()).add(value);
                    } else {
                        valuesWithoutTargetField.add(value);
                    }
                }
            } else if (transformedValue instanceof Map) {
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) transformedValue).entrySet()) {
                    tempResults.computeIfAbsent(entry.getKey().toString(), k -> new ArrayList<>()).add(entry.getValue());
                }
            } else if (transformedValue != null) {
                if (mapping.getTargetField() != null && !mapping.getTargetField().isEmpty()) {
                    tempResults.computeIfAbsent(mapping.getTargetField(), k -> new ArrayList<>()).add(transformedValue);
                } else {
                    valuesWithoutTargetField.add(transformedValue);
                }
            }
        }

        // Zip per-index values into result objects
        int numResults = tempResults.values().stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < numResults; i++) {
            Map<String, Object> resultObj = new LinkedHashMap<>();
            for (Map.Entry<String, List<Object>> entry : tempResults.entrySet()) {
                if (i < entry.getValue().size()) {
                    populateNestedField(resultObj, entry.getKey(), entry.getValue().get(i));
                }
            }
            if (!resultObj.isEmpty()) {
                arrayResults.add(resultObj);
            }
        }

        arrayResults.addAll(valuesWithoutTargetField);

        if (arrayResults.isEmpty() && targetSchema.getDefaultValue() != null) {
            arrayResults.add(targetSchema.getDefaultValue());
        }

        return arrayResults.isEmpty() ? null : arrayResults;
    }

    // ── Object schema ────────────────────────────────────────────────────────

    private Object handleObjectSchema(DocumentContext inputContext, TargetSchema targetSchema, String fieldName) {
        Map<String, Object> objectResults = new LinkedHashMap<>();

        for (SchemaMapping mapping : targetSchema.getMappings()) {
            List<String> jsonPaths = mapping.getJsonPaths();
            Object transformedValue;

            if (mapping.getTransformationClass() != null) {
                transformedValue = executeTransformation(inputContext, mapping, jsonPaths);
            } else {
                List<Object> extracted = extractValues(inputContext, jsonPaths);
                transformedValue = extracted.isEmpty() ? null : extracted.get(0);
            }

            transformedValue = usableObjectValue(mapping, transformedValue, fieldName);
            if (transformedValue == null) {
                String type = mapping.getType() != null ? mapping.getType() : targetSchema.getType();
                transformedValue = usableObjectValue(mapping,
                        handleFallbacks(inputContext, mapping.getFallbacks(), fieldName, type), fieldName);
            }
            if (transformedValue != null) {
                placeObjectValue(objectResults, mapping, transformedValue);
            }
        }

        if (objectResults.isEmpty() && targetSchema.getDefaultValue() != null) {
            try {
                return mapper.readValue(targetSchema.getDefaultValue(), Map.class);
            } catch (Exception e) {
                return targetSchema.getDefaultValue();
            }
        }

        return objectResults.isEmpty() ? null : objectResults;
    }

    /** With {@code merge_object}, only an object can be placed; anything else counts as no value. */
    private Object usableObjectValue(SchemaMapping mapping, Object value, String fieldName) {
        if (value == null || !mapping.isMergeObject() || value instanceof Map) {
            return value;
        }
        log.warn("merge_object needs an object value; ignoring the value; field={}", fieldName);
        return null;
    }

    @SuppressWarnings("unchecked")
    private void placeObjectValue(Map<String, Object> results, SchemaMapping mapping, Object value) {
        if (mapping.isMergeObject()) {
            results.putAll((Map<String, Object>) value);
        } else {
            populateNestedField(results, mapping.getTargetField(), value);
        }
    }

    // ── String/primitive schema ──────────────────────────────────────────────

    private Object handlePrimitiveSchema(DocumentContext inputContext, TargetSchema targetSchema, String fieldName) {
        StringBuilder result = null;

        for (SchemaMapping mapping : targetSchema.getMappings()) {
            List<String> jsonPaths = mapping.getJsonPaths();
            Object transformedValue;

            if (mapping.getTransformationClass() != null) {
                transformedValue = executeTransformation(inputContext, mapping, jsonPaths);
            } else {
                transformedValue = concatenateValuesSimple(inputContext, jsonPaths, mapping.getSysArgs());
            }

            if (transformedValue != null) {
                if (result == null) result = new StringBuilder();
                result.append(transformedValue);
            } else {
                String type = mapping.getType() != null ? mapping.getType() : targetSchema.getType();
                transformedValue = handleFallbacks(inputContext, mapping.getFallbacks(), fieldName, type);
                if (transformedValue != null) {
                    if (result == null) result = new StringBuilder();
                    result.append(transformedValue);
                }
            }
        }

        if (result == null && targetSchema.getDefaultValue() != null) {
            return targetSchema.getDefaultValue();
        }

        return result != null ? result.toString() : null;
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private Object executeTransformation(DocumentContext inputContext, SchemaMapping mapping, List<String> jsonPaths) {
        try {
            Transformation transformation = jsonSchemaLoader.getTransformationCache().get(mapping.getTransformationClass());
            return transformation.transformWithPaths(inputContext, jsonPaths, mapping.getSysArgs());
        } catch (Exception e) {
            log.warn("Transformation failed for class='{}'; exception={}", mapping.getTransformationClass(), e.getClass().getSimpleName());
        }
        return null;
    }

    private Object handleFallbacks(DocumentContext inputContext, List<FallbackConfig> fallbacks,
                                    String fieldName, String type) {
        if (fallbacks == null || fallbacks.isEmpty()) return null;

        for (FallbackConfig fallback : fallbacks) {
            try {
                Object result;
                if (fallback.getTransformationClass() != null) {
                    Transformation transformation = jsonSchemaLoader.getTransformationCache().get(fallback.getTransformationClass());
                    result = transformation.transformWithPaths(inputContext, fallback.getJsonPaths(), fallback.getSysArgs());
                } else {
                    result = concatenateValuesSimple(inputContext, fallback.getJsonPaths(), fallback.getSysArgs());
                    if (StringUtils.equalsIgnoreCase(type, "boolean") && result != null) {
                        result = BooleanUtils.toBoolean((String) result);
                    }
                }

                if (result != null) {
                    List<Object> values = (result instanceof List)
                            ? (List<Object>) result : List.of(result);
                    if (!values.isEmpty()) {
                        return values.get(0);
                    }
                }
            } catch (Exception e) {
                log.warn("Fallback failed for field='{}'; exception={}", fieldName, e.getClass().getSimpleName());
            }
        }
        return null;
    }

    private List<Object> handleFallbacksForArray(DocumentContext inputContext, List<FallbackConfig> fallbacks,
                                                  String fieldName) {
        List<Object> values = new ArrayList<>();
        if (fallbacks == null || fallbacks.isEmpty()) return null;

        for (FallbackConfig fallback : fallbacks) {
            try {
                Object result;
                if (fallback.getTransformationClass() != null) {
                    Transformation transformation = jsonSchemaLoader.getTransformationCache().get(fallback.getTransformationClass());
                    result = transformation.transformWithPaths(inputContext, fallback.getJsonPaths(), fallback.getSysArgs());
                } else {
                    List<Object> extracted = extractValues(inputContext, fallback.getJsonPaths());
                    result = extracted.isEmpty() ? null : extracted;
                }

                if (result instanceof List) {
                    values.addAll((List<?>) result);
                } else if (result != null) {
                    values.add(result);
                }
            } catch (Exception e) {
                log.warn("Array fallback failed for field='{}'; exception={}", fieldName, e.getClass().getSimpleName());
            }
        }
        return values.isEmpty() ? null : values;
    }

    private List<Object> extractValues(DocumentContext context, List<String> jsonPaths) {
        List<Object> extracted = new ArrayList<>();
        for (String jsonPath : jsonPaths) {
            if (jsonPath == null || jsonPath.trim().isEmpty()) continue;
            try {
                Object result = context.read(jsonPath);
                if (result instanceof Collection) {
                    extracted.addAll((Collection<?>) result);
                } else if (result != null) {
                    extracted.add(result);
                }
            } catch (Exception e) {
                log.warn("Error extracting path='{}'; exception={}", jsonPath, e.getClass().getSimpleName());
            }
        }
        return extracted;
    }

    private String concatenateValuesSimple(DocumentContext context, List<String> jsonPaths,
                                            Map<String, Object> sysArgs) {
        String separator = (sysArgs != null) ? (String) sysArgs.getOrDefault("separator", " ") : " ";
        StringBuilder result = null;

        for (String jsonPath : jsonPaths) {
            try {
                Object readValue = context.read(jsonPath);
                List<?> values = (readValue instanceof List) ? (List<?>) readValue : List.of(readValue);
                for (Object v : values) {
                    if (v == null) continue;
                    if (result == null) {
                        result = new StringBuilder();
                    } else {
                        result.append(separator);
                    }
                    result.append(v);
                }
            } catch (PathNotFoundException e) {
                log.warn("Path not found: '{}'", jsonPath);
            } catch (Exception e) {
                log.warn("Error reading path='{}'; exception={}", jsonPath, e.getClass().getSimpleName());
            }
        }
        return result != null ? result.toString() : null;
    }

    /**
     * Writes {@code value} into {@code map} at the dot-notation key path {@code targetField}.
     * Intermediate maps are created as needed. If the final key already holds a value, it is
     * promoted to a list and the new value appended.
     */
    private void populateNestedField(Map<String, Object> map, String targetField, Object value) {
        if (targetField == null || targetField.isEmpty()) return;

        String[] keys = targetField.split("\\.");
        Map<String, Object> current = map;
        for (int i = 0; i < keys.length - 1; i++) {
            current = (Map<String, Object>) current.computeIfAbsent(keys[i], k -> new LinkedHashMap<>());
        }
        String finalKey = keys[keys.length - 1];
        if (current.containsKey(finalKey)) {
            Object existing = current.get(finalKey);
            if (existing instanceof List) {
                ((List<Object>) existing).add(value);
            } else {
                List<Object> list = new ArrayList<>();
                list.add(existing);
                list.add(value);
                current.put(finalKey, list);
            }
        } else {
            current.put(finalKey, value);
        }
    }
}
