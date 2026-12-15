package com.intuit.json2jsontransformer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.intuit.json2jsontransformer.config.JsonTransformerConfig;
import com.intuit.json2jsontransformer.exceptions.MissingFieldsException;
import com.intuit.json2jsontransformer.transform.Transformation;
import com.intuit.json2jsontransformer.transformations.JsonSchemaLoader;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** {@code merge_object}: an object mapping can place the object read from a path as is, with no nesting. */
public class ObjectMergeTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode run(String fieldJson, String input) throws Exception {
        return run(fieldJson, input, new HashMap<>());
    }

    private static JsonNode run(String fieldJson, String input, Map<String, Transformation> cache) throws Exception {
        String config = "{\"parser_configs\":[" + fieldJson + "]}";
        JsonSchemaLoader loader = mock(JsonSchemaLoader.class);
        when(loader.getConfigsMap()).thenReturn(Map.of("t", List.of(MAPPER.readValue(config, JsonTransformerConfig.class))));
        when(loader.getTransformationCache()).thenReturn(cache);
        return MAPPER.readTree(new JsonTransformer(loader).transformJson(input, "t"));
    }

    private static String objectField(boolean mandatory, String defaultValue, String mappings) {
        return "{\"field_name\":\"f\",\"is_mandatory\":" + mandatory + ",\"target_schema\":{\"type\":\"object\""
                + (defaultValue != null ? ",\"default_value\":\"" + defaultValue + "\"" : "")
                + ",\"mappings\":[" + mappings + "]}}";
    }

    @Test
    public void testMergeObject_placesTheObjectAsIs_withNoNesting() throws Exception {
        JsonNode out = run(objectField(false, null, "{\"json_paths\":[\"$.src\"],\"merge_object\":true}"),
                "{\"src\":{\"a\":1,\"b\":{\"c\":\"x\"}}}");
        assertEquals("{\"a\":1,\"b\":{\"c\":\"x\"}}", out.get("f").toString());
    }

    @Test
    public void testMergeObject_combinesWithOtherMappings() throws Exception {
        JsonNode out = run(objectField(false, null,
                        "{\"json_paths\":[\"$.src\"],\"merge_object\":true},"
                                + "{\"json_paths\":[\"$.id\"],\"target_field\":\"id\"}"),
                "{\"src\":{\"a\":1},\"id\":\"i1\"}");
        assertEquals("{\"a\":1,\"id\":\"i1\"}", out.get("f").toString());
    }

    @Test
    public void testMergeObject_laterMappingWinsOnKeyClash() throws Exception {
        JsonNode out = run(objectField(false, null,
                        "{\"json_paths\":[\"$.one\"],\"merge_object\":true},"
                                + "{\"json_paths\":[\"$.two\"],\"merge_object\":true}"),
                "{\"one\":{\"a\":1,\"b\":1},\"two\":{\"b\":2}}");
        assertEquals("{\"a\":1,\"b\":2}", out.get("f").toString());
    }

    @Test
    public void testMergeObject_plainPathFallback_isStringified_soItIsNotAnObject_andIsDropped() throws Exception {
        // Existing fallback behaviour: a fallback without a class joins its values into a string.
        // The second field proves nothing threw: an exception would be swallowed and end the whole config.
        String later = "{\"field_name\":\"g\",\"target_schema\":{\"type\":\"string\",\"mappings\":[{\"json_paths\":[\"$.s\"]}]}}";
        JsonNode out = run(objectField(false, null,
                        "{\"json_paths\":[\"$.s\"],\"merge_object\":true,\"fallbacks\":[{\"json_paths\":[\"$.fb\"]}]}")
                        + "," + later,
                "{\"s\":\"text\",\"fb\":{\"k\":\"v\"}}");
        assertFalse(out.has("f"));
        assertEquals("text", out.get("g").asText());
    }

    @Test
    public void testMergeObject_fallbackClassReturningAnObject_isMerged() throws Exception {
        String cls = "test.MapFallback";
        Map<String, Transformation> cache = new HashMap<>();
        cache.put(cls, (ctx, paths, args) -> Map.of("k", "v"));
        JsonNode out = run(objectField(false, null,
                        "{\"json_paths\":[\"$.s\"],\"merge_object\":true,"
                                + "\"fallbacks\":[{\"json_paths\":[\"$.fb\"],\"transformation_class\":\"" + cls + "\"}]}"),
                "{\"s\":\"text\"}", cache);
        assertEquals("{\"k\":\"v\"}", out.get("f").toString());
    }

    @Test
    public void testMergeObject_notAnObject_andNoFallback_isDropped() throws Exception {
        JsonNode out = run(objectField(false, null, "{\"json_paths\":[\"$.s\"],\"merge_object\":true}"),
                "{\"s\":[1,2]}");
        assertFalse(out.has("f"));
    }

    @Test
    public void testMergeObject_missingPath_usesDefaultValue() throws Exception {
        JsonNode out = run(objectField(false, "{\\\"d\\\":1}", "{\"json_paths\":[\"$.nope\"],\"merge_object\":true}"),
                "{}");
        assertEquals("{\"d\":1}", out.get("f").toString());
    }

    @Test
    public void testMergeObject_missingPathOnMandatoryField_isReported() {
        MissingFieldsException ex = assertThrows(MissingFieldsException.class,
                () -> run(objectField(true, null, "{\"json_paths\":[\"$.nope\"],\"merge_object\":true}"), "{}"));
        assertEquals(List.of("f"), ex.getFieldList());
    }

    // ── nothing changes when the flag is not set ──────────────────────────────────────────────

    @Test
    public void testWithoutFlag_targetFieldStillNests() throws Exception {
        JsonNode out = run(objectField(false, null, "{\"json_paths\":[\"$.src\"],\"target_field\":\"a\"}"),
                "{\"src\":{\"k\":1}}");
        assertEquals("{\"a\":{\"k\":1}}", out.get("f").toString());
    }

    @Test
    public void testWithoutFlag_noTargetField_isStillDropped() throws Exception {
        JsonNode out = run(objectField(false, null, "{\"json_paths\":[\"$.src\"]}"), "{\"src\":{\"k\":1}}");
        assertFalse(out.has("f"));
    }

    @Test
    public void testFlagExplicitlyFalse_behavesLikeNoFlag() throws Exception {
        JsonNode out = run(objectField(false, null,
                        "{\"json_paths\":[\"$.src\"],\"target_field\":\"a\",\"merge_object\":false}"),
                "{\"src\":{\"k\":1}}");
        assertEquals("{\"a\":{\"k\":1}}", out.get("f").toString());
    }
}
