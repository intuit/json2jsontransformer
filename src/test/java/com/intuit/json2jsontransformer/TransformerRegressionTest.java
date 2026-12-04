package com.intuit.json2jsontransformer;

import com.fasterxml.jackson.databind.JsonNode;
import com.intuit.json2jsontransformer.exceptions.MissingFieldsException;
import com.intuit.json2jsontransformer.transform.Transformation;
import com.intuit.json2jsontransformer.transformations.JsonSchemaLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static com.intuit.json2jsontransformer.TypedTransformationClassTest.CLASS_NAME;
import static com.intuit.json2jsontransformer.TypedTransformationClassTest.FALLBACK_CLASS_NAME;
import static com.intuit.json2jsontransformer.TypedTransformationClassTest.field;
import static com.intuit.json2jsontransformer.TypedTransformationClassTest.oneField;
import static com.intuit.json2jsontransformer.TypedTransformationClassTest.run;
import static com.intuit.json2jsontransformer.TypedTransformationClassTest.runWithCache;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Behaviour that existed before {@code integer}/{@code boolean} mappings honoured
 * {@code transformation_class} and must not change. Every test here also passes on v1.0.0
 * (checked by running this class against that code), so it guards against regressions.
 */
public class TransformerRegressionTest {

    private static String paths(String... p) {
        StringBuilder sb = new StringBuilder("\"json_paths\":[");
        for (int i = 0; i < p.length; i++) {
            sb.append(i > 0 ? "," : "").append('"').append(p[i]).append('"');
        }
        return sb.append(']').toString();
    }

    private static String mapping(String pathsJson, String extra) {
        return "{" + pathsJson + (extra == null ? "" : "," + extra) + "}";
    }

    private static String fallbacks(String... entries) {
        return "\"fallbacks\":[" + String.join(",", entries) + "]";
    }

    private static String fb(String... p) {
        return "{" + paths(p) + "}";
    }

    private static JsonNode one(String type, String mappings, String input) throws Exception {
        return run(oneField("f", false, type, mappings, null), null, input);
    }

    // ── string mapping stringifies whatever the path holds ─────────────────────────────────────

    static Stream<Arguments> stringifiedValues() {
        return Stream.of(
                Arguments.of("{\"v\":{\"k\":\"v\"}}", "$.v", "{k=v}"),
                Arguments.of("{\"v\":{}}", "$.v", "{}"),
                Arguments.of("{\"v\":[1,2]}", "$.v[*]", "1 2"),
                Arguments.of("{\"v\":1.7E12}", "$.v", "1.7E12"),
                Arguments.of("{\"v\":2.5}", "$.v", "2.5"),
                Arguments.of("{\"v\":12}", "$.v", "12"),
                Arguments.of("{\"v\":true}", "$.v", "true"),
                Arguments.of("{\"v\":\"TRUE\"}", "$.v", "TRUE"),   // a string value is not touched
                Arguments.of("{\"v\":\"\"}", "$.v", ""));
    }

    @ParameterizedTest(name = "string, input={0}, path={1} -> \"{2}\"")
    @MethodSource("stringifiedValues")
    public void testStringMapping_stringifiesValue(String input, String path, String expected) throws Exception {
        JsonNode out = one("string", mapping(paths(path), null), input);
        assertEquals(expected, out.get("f").asText());
        assertTrue(out.get("f").isTextual(), "string mapping must write a JSON string, was " + out.get("f"));
    }

    @Test
    public void testStringMapping_missingPathIsOmitted() throws Exception {
        assertFalse(one("string", mapping(paths("$.missing"), null), "{}").has("f"));
    }

    // ── several json_paths and fallbacks ───────────────────────────────────────────────────────

    @Test
    public void testSeveralPathsInOneMapping_areJoinedWithASpace() throws Exception {
        assertEquals("x y", one("string", mapping(paths("$.a", "$.b"), null), "{\"a\":\"x\",\"b\":\"y\"}").get("f").asText());
        assertEquals("y", one("string", mapping(paths("$.a", "$.b"), null), "{\"b\":\"y\"}").get("f").asText());
    }

    @Test
    public void testStringFallback_missingPrimaryFallsBack() throws Exception {
        String m = mapping(paths("$.missing"), fallbacks(fb("$.b")));
        assertEquals("y", one("string", m, "{\"b\":\"y\"}").get("f").asText());
    }

    @Test
    public void testStringFallback_nullPrimaryFallsBack() throws Exception {
        String m = mapping(paths("$.v"), fallbacks(fb("$.b")));
        assertEquals("y", one("string", m, "{\"v\":null,\"b\":\"y\"}").get("f").asText());
    }

    @Test
    public void testStringFallback_emptyStringPrimaryCountsAsPresent() throws Exception {
        String m = mapping(paths("$.v"), fallbacks(fb("$.b")));
        assertEquals("", one("string", m, "{\"v\":\"\",\"b\":\"y\"}").get("f").asText());
    }

    @Test
    public void testStringFallback_objectPrimaryStopsTheSearchAndIsStringified() throws Exception {
        String m = mapping(paths("$.v"), fallbacks(fb("$.b")));
        assertEquals("{k=v}", one("string", m, "{\"v\":{\"k\":\"v\"},\"b\":\"y\"}").get("f").asText());
    }

    @Test
    public void testStringFallback_severalPathsInOneEntryAreJoined_firstNonNullNeedsOneEntryPerPath() throws Exception {
        String joined = mapping(paths("$.missing"), fallbacks(fb("$.b", "$.c")));
        assertEquals("y z", one("string", joined, "{\"b\":\"y\",\"c\":\"z\"}").get("f").asText());

        String perPath = mapping(paths("$.missing"), fallbacks(fb("$.b"), fb("$.c")));
        assertEquals("z", one("string", perPath, "{\"c\":\"z\"}").get("f").asText());
        assertEquals("y", one("string", perPath, "{\"b\":\"y\",\"c\":\"z\"}").get("f").asText());
    }

    // ── object and array shapes ────────────────────────────────────────────────────────────────

    @Test
    public void testObjectMapping_nestsTheValueUnderTargetField() throws Exception {
        JsonNode out = one("object", mapping(paths("$.v"), "\"target_field\":\"a\""), "{\"v\":\"x\"}");
        assertEquals("{\"a\":\"x\"}", out.get("f").toString());
    }

    @Test
    public void testArrayMapping_wrapsAScalarAndSpreadsAList() throws Exception {
        assertEquals("[\"x\"]", one("array", mapping(paths("$.s"), null), "{\"s\":\"x\"}").get("f").toString());
        assertEquals("[1,2]", one("array", mapping(paths("$.v[*]"), null), "{\"v\":[1,2]}").get("f").toString());
    }

    // ── fallbacks work on array/object, and are NOT evaluated on integer/boolean ──────────────

    @Test
    public void testFallbacks_areEvaluatedForArrayAndObject() throws Exception {
        JsonNode arr = one("array", mapping(paths("$.missing"), fallbacks(fb("$.b[*]"))), "{\"b\":[1,2]}");
        assertEquals("[1,2]", arr.get("f").toString());

        JsonNode obj = one("object", mapping(paths("$.missing"), "\"target_field\":\"a\"," + fallbacks(fb("$.b"))), "{\"b\":\"y\"}");
        assertEquals("{\"a\":\"y\"}", obj.get("f").toString());
    }

    /** Known gap, documented on purpose: do not assume fallbacks work on integer/boolean mappings. */
    @Test
    public void testFallbacks_areNotEvaluatedForIntegerAndBoolean() throws Exception {
        String intMapping = mapping(paths("$.missing"), fallbacks(fb("$.n")));
        String boolMapping = mapping(paths("$.missing"), fallbacks(fb("$.b")));
        String input = "{\"n\":\"5\",\"b\":\"true\"}";

        assertFalse(one("integer", intMapping, input).has("f"), "integer fallback was evaluated");
        assertFalse(one("boolean", boolMapping, input).has("f"), "boolean fallback was evaluated");

        // with default_value the default still applies
        JsonNode withDefault = run(oneField("f", false, "integer", intMapping, "7"), null, input);
        assertEquals(7, withDefault.get("f").intValue());
    }

    @Test
    public void testFallbackClass_isNotCalledForIntegerAndBoolean() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Transformation fallback = (ctx, p, a) -> {
            calls.incrementAndGet();
            return 5;
        };
        for (String type : new String[]{"integer", "boolean"}) {
            String m = mapping(paths("$.missing"),
                    fallbacks("{" + paths("$.n") + ",\"transformation_class\":\"" + FALLBACK_CLASS_NAME + "\"}"));
            JsonNode out = runWithCache(oneField("f", false, type, m, null), Map.of(FALLBACK_CLASS_NAME, fallback), "{\"n\":1}");
            assertFalse(out.has("f"), type + " fallback class result was written");
        }
        assertEquals(0, calls.get());
    }

    // ── mandatory check is "value == null" and nothing else ───────────────────────────────────

    @Test
    public void testMandatory_emptyStringAndFalseCountAsPresent() throws Exception {
        assertEquals("", run(oneField("f", true, "string", mapping(paths("$.v"), null), null), null, "{\"v\":\"\"}").get("f").asText());
        assertFalse(run(oneField("f", true, "boolean", mapping(paths("$.v"), null), null), null, "{\"v\":false}").get("f").booleanValue());
    }

    @Test
    public void testMandatory_unusableIntegerAndBooleanAreReportedMissing() {
        assertThrows(MissingFieldsException.class,
                () -> run(oneField("f", true, "integer", mapping(paths("$.v"), null), null), null, "{\"v\":\"abc\"}"));
        assertThrows(MissingFieldsException.class,
                () -> run(oneField("f", true, "boolean", mapping(paths("$.v"), null), null), null, "{\"v\":\"abc\"}"));
    }

    // ── the old "injector" workaround keeps working (and is order dependent) ──────────────────

    private static Transformation injector() {
        return (ctx, p, a) -> {
            ctx.put("$", "year", 2026);
            return null;
        };
    }

    private static String injectorField() {
        return field("inject", false, "string", mapping(paths("$.x"), "\"transformation_class\":\"" + CLASS_NAME + "\""), null);
    }

    @Test
    public void testInjectorWorkaround_laterPlainIntegerMappingReadsTheInjectedValue() throws Exception {
        String config = "{\"parser_configs\":[" + injectorField() + ","
                + field("year", false, "integer", mapping(paths("$.year"), null), null) + "]}";
        JsonNode out = run(config, injector(), "{\"x\":1}");
        assertFalse(out.has("inject"));
        assertEquals(2026, out.get("year").intValue());
    }

    @Test
    public void testInjectorWorkaround_dependsOnMappingOrder() throws Exception {
        String config = "{\"parser_configs\":["
                + field("year", false, "integer", mapping(paths("$.year"), null), null) + "," + injectorField() + "]}";
        assertFalse(run(config, injector(), "{\"x\":1}").has("year"));
    }

    // ── config loading ─────────────────────────────────────────────────────────────────────────

    private static void writeConfig(Path dir, String json) throws Exception {
        Files.createDirectories(dir.resolve("t"));
        Files.write(dir.resolve("t").resolve("config.json"), json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void testLoader_validatesNothingAtLoad_unknownTypeIsTreatedAsString(@TempDir Path dir) throws Exception {
        writeConfig(dir, "{\"parser_configs\":[" + field("f", false, "banana", mapping(paths("$.v"), null), null) + "]}");
        JsonTransformer transformer = new JsonTransformer(new JsonSchemaLoader(dir));
        assertEquals("{\"f\":\"x\"}", transformer.transformJson("{\"v\":\"x\"}", "t"));
    }

    @Test
    public void testLoader_failsAtLoadForAClassThatCannotBeInstantiated_whateverTheType(@TempDir Path dir) throws Exception {
        for (String type : new String[]{"string", "integer", "boolean"}) {
            writeConfig(dir, "{\"parser_configs\":["
                    + field("f", false, type, mapping(paths("$.v"), "\"transformation_class\":\"no.such.Clazz\""), null) + "]}");
            assertThrows(RuntimeException.class, () -> new JsonSchemaLoader(dir), type);
        }
    }
}
