package com.intuit.json2jsontransformer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.intuit.json2jsontransformer.config.JsonTransformerConfig;
import com.intuit.json2jsontransformer.exceptions.MissingFieldsException;
import com.intuit.json2jsontransformer.transform.Transformation;
import com.intuit.json2jsontransformer.transformations.JsonSchemaLoader;
import com.jayway.jsonpath.DocumentContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@code integer} and {@code boolean} mappings must call {@code transformation_class}
 * when it is set, and write the typed result. Configs without a class must behave as before.
 *
 * <p>Configs are built in code and the classes are stubs, so each test controls exactly what
 * the "class" returns. The input payload always holds a value that differs from the class
 * result, so a handler that ignores the class cannot pass by accident.
 */
public class TypedTransformationClassTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    static final String CLASS_NAME = "test.StubTransformation";
    static final String FALLBACK_CLASS_NAME = "test.StubFallbackTransformation";

    // ── 1. The acceptance-criteria test: real 2026 and true, not "2026" / "true" ──────────────

    @Test
    public void testClassReturningIntegerAndBoolean_writesRealNumberAndBoolean() throws Exception {
        String config = "{\"parser_configs\":["
                + field("year", false, "integer", mapping("$.year", CLASS_NAME), null)
                + ","
                + field("flag", false, "boolean", mapping("$.flag", CLASS_NAME), null)
                + "]}";
        // Class answers by field: the payload holds 1999 / "false", the class says 2026 / true.
        Transformation byPath = (ctx, paths, args) -> paths.contains("$.year") ? (Object) Integer.valueOf(2026) : Boolean.TRUE;

        JsonNode out = run(config, byPath, "{\"year\":\"1999\",\"flag\":\"false\"}");

        assertTrue(out.get("year").isInt(), "year must be a JSON number, was " + out.get("year"));
        assertEquals(2026, out.get("year").intValue());
        assertTrue(out.get("flag").isBoolean(), "flag must be a JSON boolean, was " + out.get("flag"));
        assertTrue(out.get("flag").booleanValue());
    }

    // ── 2. Configs without a class behave as before (characterisation of current behaviour) ───

    static Stream<Arguments> plainIntegerReads() {
        return Stream.of(
                Arguments.of("{\"v\":\"2026\"}", 2026),     // numeric string -> number
                Arguments.of("{\"v\":2026}", 2026),         // Integer
                Arguments.of("{\"v\":2000000000}", 2000000000), // fits in int
                Arguments.of("{\"v\":\"abc\"}", null),      // junk omitted
                Arguments.of("{\"v\":20.5}", null),         // Double is not read as integer
                Arguments.of("{}", null)                    // missing path omitted
        );
    }

    @ParameterizedTest(name = "no class, integer, input={0} -> {1}")
    @MethodSource("plainIntegerReads")
    public void testNoClass_integer_behavesAsBefore(String input, Integer expected) throws Exception {
        String config = oneField("n", false, "integer", mapping("$.v", null), null);
        JsonNode out = run(config, null, input);
        if (expected == null) {
            assertFalse(out.has("n"), "expected omitted but got " + out);
        } else {
            assertTrue(out.has("n"), "expected field n but got " + out);
            assertTrue(out.get("n").isInt());
            assertEquals(expected.intValue(), out.get("n").intValue());
        }
    }

    static Stream<Arguments> plainBooleanReads() {
        return Stream.of(
                Arguments.of("{\"v\":\"true\"}", Boolean.TRUE),
                Arguments.of("{\"v\":\"false\"}", Boolean.FALSE),
                Arguments.of("{\"v\":true}", Boolean.TRUE),
                Arguments.of("{\"v\":false}", Boolean.FALSE),
                Arguments.of("{\"v\":\"TRUE\"}", Boolean.TRUE),   // case-insensitive
                Arguments.of("{\"v\":\"False\"}", Boolean.FALSE),
                Arguments.of("{\"v\":\"tRuE\"}", Boolean.TRUE),
                Arguments.of("{\"v\":\" true\"}", null),         // whitespace is still not trimmed
                Arguments.of("{\"v\":\"abc\"}", null),      // junk omitted
                Arguments.of("{\"v\":1}", null),            // numbers are not read as boolean
                Arguments.of("{}", null)                    // missing path omitted
        );
    }

    @ParameterizedTest(name = "no class, boolean, input={0} -> {1}")
    @MethodSource("plainBooleanReads")
    public void testNoClass_boolean_behavesAsBefore(String input, Boolean expected) throws Exception {
        String config = oneField("b", false, "boolean", mapping("$.v", null), null);
        JsonNode out = run(config, null, input);
        if (expected == null) {
            assertFalse(out.has("b"), "expected omitted but got " + out);
        } else {
            assertTrue(out.has("b"), "expected field b but got " + out);
            assertTrue(out.get("b").isBoolean());
            assertEquals(expected.booleanValue(), out.get("b").booleanValue());
        }
    }

    @Test
    public void testNoClass_defaultValueStillApplies() throws Exception {
        String config = "{\"parser_configs\":["
                + field("n", false, "integer", mapping("$.missing", null), "7") + ","
                + field("b", false, "boolean", mapping("$.missing", null), "true")
                + "]}";
        JsonNode out = run(config, null, "{}");
        assertEquals(7, out.get("n").intValue());
        assertTrue(out.get("b").booleanValue());
    }

    @Test
    public void testNoClass_booleanDefaultValueIsCaseInsensitive() throws Exception {
        String config = "{\"parser_configs\":["
                + field("t", false, "boolean", mapping("$.missing", null), "TRUE") + ","
                + field("f", false, "boolean", mapping("$.missing", null), "False")
                + "]}";
        JsonNode out = run(config, null, "{}");
        assertTrue(out.has("t") && out.has("f"), "expected both defaults but got " + out);
        assertTrue(out.get("t").isBoolean());
        assertTrue(out.get("t").booleanValue());
        assertTrue(out.get("f").isBoolean());
        assertFalse(out.get("f").booleanValue());
    }

    // ── 3. Class result of another type is coerced like a plain path read (decision 1) ────────

    static Stream<Arguments> integerClassResults() {
        return Stream.of(
                Arguments.of(2026, 2026),
                Arguments.of(2026L, 2026),          // Long -> int
                Arguments.of("2026", 2026),         // numeric String -> int
                Arguments.of("abc", null),          // junk omitted
                Arguments.of(20.5d, null),          // Double omitted, same as a plain read
                Arguments.of(Boolean.TRUE, null),
                Arguments.of(new HashMap<>(), null)
        );
    }

    @ParameterizedTest(name = "integer, class returns {0} -> {1}")
    @MethodSource("integerClassResults")
    public void testInteger_classResultIsCoercedLikePlainRead(Object classResult, Integer expected) throws Exception {
        String config = oneField("n", false, "integer", mapping("$.v", CLASS_NAME), null);
        JsonNode out = run(config, (ctx, paths, args) -> classResult, "{\"v\":1999}");
        if (expected == null) {
            assertFalse(out.has("n"), "expected omitted but got " + out);
        } else {
            assertTrue(out.has("n"), "expected field n but got " + out);
            assertTrue(out.get("n").isInt());
            assertEquals(expected.intValue(), out.get("n").intValue());
        }
    }

    static Stream<Arguments> booleanClassResults() {
        return Stream.of(
                Arguments.of(Boolean.TRUE, Boolean.TRUE),
                Arguments.of(Boolean.FALSE, Boolean.FALSE),
                Arguments.of("true", Boolean.TRUE),     // String coerced
                Arguments.of("false", Boolean.FALSE),
                Arguments.of("TRUE", Boolean.TRUE),     // case-insensitive
                Arguments.of("False", Boolean.FALSE),
                Arguments.of("abc", null),              // junk omitted
                Arguments.of(1, null),                  // number omitted, same as a plain read
                Arguments.of(new ArrayList<>(), null)
        );
    }

    @ParameterizedTest(name = "boolean, class returns {0} -> {1}")
    @MethodSource("booleanClassResults")
    public void testBoolean_classResultIsCoercedLikePlainRead(Object classResult, Boolean expected) throws Exception {
        String config = oneField("b", false, "boolean", mapping("$.v", CLASS_NAME), null);
        JsonNode out = run(config, (ctx, paths, args) -> classResult, "{\"v\":\"no\"}");
        if (expected == null) {
            assertFalse(out.has("b"), "expected omitted but got " + out);
        } else {
            assertTrue(out.has("b"), "expected field b but got " + out);
            assertTrue(out.get("b").isBoolean());
            assertEquals(expected.booleanValue(), out.get("b").booleanValue());
        }
    }

    // ── 4. Class returns null (decision 2) ─────────────────────────────────────────────────────

    @Test
    public void testClassReturningNull_omitsField_notReadingThePathInstead() throws Exception {
        String config = "{\"parser_configs\":["
                + field("n", false, "integer", mapping("$.v", CLASS_NAME), null) + ","
                + field("b", false, "boolean", mapping("$.flag", CLASS_NAME), null)
                + "]}";
        // The paths hold usable values; a class that says "no value" must still win.
        JsonNode out = run(config, (ctx, paths, args) -> null, "{\"v\":\"5\",\"flag\":\"true\"}");
        assertFalse(out.has("n"), "class said null, so the plain path value must not leak: " + out);
        assertFalse(out.has("b"));
    }

    @Test
    public void testClassReturningNull_withDefaultValue_usesDefault() throws Exception {
        String config = "{\"parser_configs\":["
                + field("n", false, "integer", mapping("$.v", CLASS_NAME), "7") + ","
                + field("b", false, "boolean", mapping("$.flag", CLASS_NAME), "true")
                + "]}";
        JsonNode out = run(config, (ctx, paths, args) -> null, "{\"v\":\"5\",\"flag\":\"false\"}");
        assertEquals(7, out.get("n").intValue());
        assertTrue(out.get("b").booleanValue(), "default_value true expected, not the path value false");
    }

    @Test
    public void testClassReturningUnusableValue_withDefaultValue_usesDefault() throws Exception {
        // Junk from a class is "no value": default_value applies (for boolean this is deliberately
        // not the plain-read quirk where a junk String returns null and skips default_value).
        String config = "{\"parser_configs\":["
                + field("n", false, "integer", mapping("$.v", CLASS_NAME), "7") + ","
                + field("b", false, "boolean", mapping("$.flag", CLASS_NAME), "true")
                + "]}";
        JsonNode out = run(config, (ctx, paths, args) -> "abc", "{\"v\":\"5\",\"flag\":\"false\"}");
        assertEquals(7, out.get("n").intValue());
        assertTrue(out.get("b").booleanValue());
    }

    @Test
    public void testClassReturningNull_mandatoryField_isReportedMissing() throws Exception {
        String config = "{\"parser_configs\":["
                + field("n", true, "integer", mapping("$.v", CLASS_NAME), null) + ","
                + field("b", true, "boolean", mapping("$.v", CLASS_NAME), null)
                + "]}";
        MissingFieldsException ex = assertThrows(MissingFieldsException.class,
                () -> run(config, (ctx, paths, args) -> null, "{\"v\":\"5\"}"));
        assertTrue(ex.getFields().contains("n"));
        assertTrue(ex.getFields().contains("b"));
    }

    // ── 5. Class throws (log and omit, like the string/array/object handlers) ──────────────────

    @Test
    public void testClassThrowing_omitsField_andDoesNotAbortOtherFields() throws Exception {
        String config = "{\"parser_configs\":["
                + field("n", false, "integer", mapping("$.v", CLASS_NAME), null) + ","
                + field("b", false, "boolean", mapping("$.flag", CLASS_NAME), null) + ","
                + field("after", false, "string", mapping("$.s", null), null)
                + "]}";
        Transformation boom = (ctx, paths, args) -> {
            throw new IllegalStateException("boom");
        };
        JsonNode out = run(config, boom, "{\"v\":\"5\",\"flag\":\"true\",\"s\":\"still here\"}");
        assertFalse(out.has("n"));
        assertFalse(out.has("b"));
        assertEquals("still here", out.get("after").asText(), "a throwing class must not abort the rest of the config");
    }

    @Test
    public void testClassThrowing_mandatoryField_isReportedMissing() {
        String config = oneField("n", true, "integer", mapping("$.v", CLASS_NAME), null);
        Transformation boom = (ctx, paths, args) -> {
            throw new IllegalStateException("boom");
        };
        MissingFieldsException ex = assertThrows(MissingFieldsException.class, () -> run(config, boom, "{\"v\":1}"));
        assertTrue(ex.getFields().contains("n"));
    }

    @Test
    public void testClassNotInCache_isTreatedLikeAFailingClass() throws Exception {
        // transformationCache has no entry for the class: must not NPE out of transformJson.
        String config = oneField("n", false, "integer", mapping("$.v", "test.DoesNotExist"), null);
        JsonNode out = run(config, (ctx, paths, args) -> 1, "{\"v\":5}");
        assertFalse(out.has("n"));
    }

    // ── 6. json_paths and sys_args are passed through to the class (decision 4a) ───────────────

    @Test
    public void testJsonPathsAndSysArgsArePassedToTheClass() throws Exception {
        String config = oneField("n", false, "integer",
                "{\"json_paths\":[\"$.a\",\"$.b\"],\"transformation_class\":\"" + CLASS_NAME + "\","
                        + "\"sys_args\":{\"mode\":\"year\"}}", null);
        List<List<String>> seenPaths = new ArrayList<>();
        List<Map<String, Object>> seenArgs = new ArrayList<>();
        Transformation spy = (ctx, paths, args) -> {
            seenPaths.add(paths);
            seenArgs.add(args);
            return 42;
        };
        JsonNode out = run(config, spy, "{\"a\":1,\"b\":2}");
        assertTrue(out.has("n"), "expected field n but got " + out);
        assertEquals(42, out.get("n").intValue());
        assertEquals(1, seenPaths.size());
        assertEquals(List.of("$.a", "$.b"), seenPaths.get(0));
        assertEquals("year", seenArgs.get(0).get("mode"));
    }

    // ── 7. Several mappings: first one that yields a value wins (decision 4b) ──────────────────

    @Test
    public void testSeveralMappings_firstMappingWithAValueWins() throws Exception {
        String config = oneField("n", false, "integer",
                mapping("$.first", CLASS_NAME) + "," + mapping("$.second", CLASS_NAME) + "," + mapping("$.third", CLASS_NAME),
                null);
        Transformation byPath = (ctx, paths, args) -> {
            switch (paths.get(0)) {
                case "$.first": return null;       // no value -> next mapping
                case "$.second": return 2;         // wins
                default: return 3;                 // must never be reached
            }
        };
        JsonNode out = run(config, byPath, "{}");
        assertTrue(out.has("n"), "expected field n but got " + out);
        assertEquals(2, out.get("n").intValue());
    }

    @Test
    public void testClassMappingAndPlainMappingMixed_classNullFallsThroughToNextMapping() throws Exception {
        String config = oneField("n", false, "integer",
                mapping("$.v", CLASS_NAME) + "," + mapping("$.plain", null), null);
        JsonNode out = run(config, (ctx, paths, args) -> null, "{\"v\":1,\"plain\":\"9\"}");
        assertTrue(out.has("n"), "expected field n but got " + out);
        assertEquals(9, out.get("n").intValue());
    }

    // ── 8. Fallbacks (decision 3: fallbacks on integer/boolean stay out of scope) ──────────────

    @Test
    public void testClassWithFallbacks_classResultIsUsed_andFallbackIsNotCalled() throws Exception {
        String config = oneField("n", false, "integer",
                "{\"json_paths\":[\"$.v\"],\"transformation_class\":\"" + CLASS_NAME + "\","
                        + "\"fallbacks\":[{\"json_paths\":[\"$.v\"],\"transformation_class\":\"" + FALLBACK_CLASS_NAME + "\"}]}",
                null);
        AtomicInteger fallbackCalls = new AtomicInteger();
        Transformation primary = (ctx, paths, args) -> 2026;
        Transformation fallback = (ctx, paths, args) -> {
            fallbackCalls.incrementAndGet();
            return 1;
        };
        JsonNode out = runWithCache(config, Map.of(CLASS_NAME, primary, FALLBACK_CLASS_NAME, fallback), "{\"v\":1999}");
        assertTrue(out.has("n"), "expected field n but got " + out);
        assertEquals(2026, out.get("n").intValue());
        assertEquals(0, fallbackCalls.get());
    }

    @Test
    public void testClassThatEditsTheInputAndReturnsAValue_valueIsWritten_andLaterMappingsSeeTheEdit() throws Exception {
        String config = "{\"parser_configs\":["
                + field("year", false, "integer", mapping("$.year", CLASS_NAME), null) + ","
                + field("seen", false, "integer", mapping("$.injected", null), null) + ","
                + field("flag", false, "boolean", mapping("$.flag", CLASS_NAME), null)
                + "]}";
        Transformation editsAndReturns = (ctx, paths, args) -> {
            ctx.put("$", "injected", 41);
            return paths.contains("$.year") ? (Object) Integer.valueOf(2026) : Boolean.TRUE;
        };

        JsonNode out = run(config, editsAndReturns, "{\"year\":1999,\"flag\":\"false\"}");

        assertEquals(2026, out.get("year").intValue());
        assertEquals(41, out.get("seen").intValue());
        assertTrue(out.get("flag").booleanValue());
    }

    // ── 9. Differential: a class result behaves exactly like the same value read from a path ──

    static Stream<Arguments> jsonLiteralAndJavaEquivalent() {
        return Stream.of(
                Arguments.of("1", 1),
                Arguments.of("0", 0),
                Arguments.of("-5", -5),
                Arguments.of("2000000000", 2000000000),
                Arguments.of("3000000000", 3000000000L),            // Long outside int range
                Arguments.of("\"7\"", "7"),
                Arguments.of("\"-7\"", "-7"),
                Arguments.of("\"abc\"", "abc"),
                Arguments.of("\"\"", ""),
                Arguments.of("\" 7\"", " 7"),
                Arguments.of("\"7.5\"", "7.5"),
                Arguments.of("2.5", 2.5d),
                Arguments.of("true", Boolean.TRUE),
                Arguments.of("false", Boolean.FALSE),
                Arguments.of("\"true\"", "true"),
                Arguments.of("\"false\"", "false"),
                Arguments.of("\"TRUE\"", "TRUE"),
                Arguments.of("\"False\"", "False"),
                Arguments.of("\"yes\"", "yes"),
                Arguments.of("\" true\"", " true"),
                Arguments.of("{}", new LinkedHashMap<>()),
                Arguments.of("[1]", List.of(1)),
                Arguments.of("2026", 2026),
                Arguments.of("2026", 2026L),                        // Long in range
                Arguments.of("\"2026\"", "2026"),
                Arguments.of("2026.0", 2026.0d),
                Arguments.of("\" 2026\"", " 2026"),
                Arguments.of("\"tRuE\"", "tRuE"),
                Arguments.of("\"true \"", "true "),
                Arguments.of("\"falſe\"", "falſe"),                // look-alike character
                Arguments.of("null", null));
    }

    @ParameterizedTest(name = "{index}: path value {0}")
    @MethodSource("jsonLiteralAndJavaEquivalent")
    public void testClassResult_matchesPlainRead_forIntegerAndBoolean(String jsonLiteral, Object javaValue) throws Exception {
        for (String type : new String[]{"integer", "boolean"}) {
            String plain = run(oneField("f", false, type, mapping("$.v", null), null), null, "{\"v\":" + jsonLiteral + "}").toString();
            String viaClass = run(oneField("f", false, type, mapping("$.v", CLASS_NAME), null), (ctx, paths, args) -> javaValue, "{\"v\":0}").toString();
            assertEquals(plain, viaClass, type + " field, value " + jsonLiteral);
        }
    }

    @Test
    public void testLongOutsideIntRange_wrapsForPlainReadAndClassResult() throws Exception {
        // Existing behaviour (the warning says "clamped", the value actually wraps); pinned, not endorsed.
        int wrapped = (int) 3_000_000_000L;
        assertEquals(wrapped, run(oneField("n", false, "integer", mapping("$.v", null), null), null, "{\"v\":3000000000}").get("n").intValue());
        assertEquals(wrapped, run(oneField("n", false, "integer", mapping("$.v", CLASS_NAME), null),
                (ctx, paths, args) -> 3_000_000_000L, "{\"v\":1}").get("n").intValue());
    }

    // ── 10. End to end: real JsonSchemaLoader, real classes, raw output text ───────────────────

    public static class YearTransformer implements Transformation {
        @Override
        public Object transformWithPaths(DocumentContext context, List<String> jsonPaths, Map<String, Object> sysArgs) {
            String date = context.read(jsonPaths.get(0));
            return Integer.valueOf(date.substring(0, 4));
        }
    }

    public static class IsRecentTransformer implements Transformation {
        @Override
        public Object transformWithPaths(DocumentContext context, List<String> jsonPaths, Map<String, Object> sysArgs) {
            String date = context.read(jsonPaths.get(0));
            return Boolean.valueOf(Integer.parseInt(date.substring(0, 4)) >= Integer.parseInt((String) sysArgs.get("since")));
        }
    }

    @Test
    public void testEndToEnd_realLoaderAndClasses_writeNumberAndBooleanLiterals(@TempDir Path dir) throws Exception {
        String prefix = TypedTransformationClassTest.class.getName();
        String config = "{\"parser_configs\":["
                + field("year", true, "integer", mapping("$.date", prefix + "$YearTransformer"), null) + ","
                + field("recent", false, "boolean",
                        "{\"json_paths\":[\"$.date\"],\"transformation_class\":\"" + prefix + "$IsRecentTransformer\",\"sys_args\":{\"since\":\"2020\"}}", null) + ","
                + field("count", false, "integer", mapping("$.count", null), null) + ","
                + field("name", false, "string", mapping("$.name", null), null)
                + "]}";
        Files.createDirectories(dir.resolve("e2e"));
        Files.write(dir.resolve("e2e").resolve("config.json"), config.getBytes(StandardCharsets.UTF_8));

        JsonTransformer transformer = new JsonTransformer(new JsonSchemaLoader(dir));
        String out = transformer.transformJson("{\"date\":\"2026-12-02\",\"count\":\"5\",\"name\":\"x\"}", "e2e");

        assertEquals("{\"year\":2026,\"recent\":true,\"count\":5,\"name\":\"x\"}", out);
        assertEquals("{\"year\":1999,\"recent\":false,\"count\":5,\"name\":\"x\"}",
                transformer.transformJson("{\"date\":\"1999-01-01\",\"count\":5,\"name\":\"x\"}", "e2e"));
    }

    // ── Helpers ────────────────────────────────────────────────────────────────────────────────

    static String mapping(String path, String clazz) {
        return "{\"json_paths\":[\"" + path + "\"]"
                + (clazz != null ? ",\"transformation_class\":\"" + clazz + "\"" : "") + "}";
    }

    static String field(String name, boolean mandatory, String type, String mappings, String defaultValue) {
        return "{\"field_name\":\"" + name + "\",\"is_mandatory\":" + mandatory
                + ",\"target_schema\":{\"type\":\"" + type + "\""
                + (defaultValue != null ? ",\"default_value\":\"" + defaultValue + "\"" : "")
                + ",\"mappings\":[" + mappings + "]}}";
    }

    static String oneField(String name, boolean mandatory, String type, String mappings, String defaultValue) {
        return "{\"parser_configs\":[" + field(name, mandatory, type, mappings, defaultValue) + "]}";
    }

    static JsonNode run(String configJson, Transformation stub, String input) throws IOException {
        Map<String, Transformation> cache = new HashMap<>();
        if (stub != null) {
            cache.put(CLASS_NAME, stub);
        }
        return runWithCache(configJson, cache, input);
    }

    static JsonNode runWithCache(String configJson, Map<String, Transformation> cache, String input) throws IOException {
        JsonTransformerConfig config = MAPPER.readValue(configJson, JsonTransformerConfig.class);
        JsonSchemaLoader loader = mock(JsonSchemaLoader.class);
        when(loader.getConfigsMap()).thenReturn(Map.of("t", List.of(config)));
        when(loader.getTransformationCache()).thenReturn(cache);
        JsonNode out = MAPPER.readTree(new JsonTransformer(loader).transformJson(input, "t"));
        assertNotNull(out);
        return out;
    }
}
