package org.json2jsontransformer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.json2jsontransformer.config.JsonTransformerConfig;
import org.json2jsontransformer.exceptions.MissingFieldsException;
import org.json2jsontransformer.transform.Transformation;
import org.json2jsontransformer.transformations.JsonSchemaLoader;
import org.junit.Assert;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import static org.junit.Assert.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class JsonTransformerTest {

    private static final String DEFAULT = "default";
    private static final String PROVIDER_ALPHA = "provider-alpha";
    private static final String PROVIDER_BETA = "provider-beta";

    // Test resource folder paths (leading slash for getResource())
    private static final String PAYLOADS = "/payloads/";
    private static final String SUGGESTIONS = "/suggestions/";
    private static final String SOURCES = "/sources/";
    private static final String BUTTONS = "/buttons/";
    private static final String CUSTOM = "/custom/";
    private static final String ITEMS = "/items/";
    private static final String ROLE = "/role/";
    private static final String CONTEXT = "/context/";
    private static final String OPTIONS = "/options/";
    private static final String ROUTE = "/route/";
    private static final String PRE_AUTH = "/preAuth/";
    private static final String STATUS_CODE = "/statusCode/";
    private static final String PROCESSING_MODE = "/processingMode/";
    private static final String MESSAGE_TYPE = "/messageType/";
    private static final String TIMESTAMP = "/timestamp/";
    private static final String ERROR_SCENARIOS = "/errorScenarios/";
    private static final String MULTI_CONFIG = "/multi-config/";

    private JsonTransformer transformer;

    @Mock
    private JsonSchemaLoader jsonSchemaLoader;
    @Mock
    private Transformation transformation;
    private JsonTransformer jsonTransformerWithMockSchema;

    @BeforeEach
    public void setUp() throws IOException, URISyntaxException {
        MockitoAnnotations.initMocks(this);
        transformer = new JsonTransformer(new JsonSchemaLoader());
        when(jsonSchemaLoader.getConfigsMap()).thenReturn(createMockConfigs());
        when(jsonSchemaLoader.getTransformationCache()).thenReturn(createMockTransformationCache());
        jsonTransformerWithMockSchema = new JsonTransformer(jsonSchemaLoader);
    }

    // ── Payload directory tests ─────────────────────────────────────────────

    static Stream<Arguments> allPayloads() throws IOException, URISyntaxException {
        return jsonFilesProvider(PAYLOADS);
    }

    static Stream<Arguments> suggestionsPayloads() throws IOException, URISyntaxException {
        return jsonFilesProvider(SUGGESTIONS);
    }

    static Stream<Arguments> sourcesPayloads() throws IOException, URISyntaxException {
        return jsonFilesProvider(SOURCES);
    }

    static Stream<Arguments> buttonsPayloads() throws IOException, URISyntaxException {
        return jsonFilesProvider(BUTTONS);
    }

    static Stream<Arguments> customPayloads() throws IOException, URISyntaxException {
        return jsonFilesProvider(CUSTOM);
    }

    static Stream<Arguments> itemsPayloads() throws IOException, URISyntaxException {
        return jsonFilesProvider(ITEMS);
    }

    static Stream<Arguments> errorScenarioPayloads() throws IOException, URISyntaxException {
        return jsonFilesProvider(ERROR_SCENARIOS);
    }

    static Stream<Arguments> timestampPayloads() throws IOException, URISyntaxException {
        return jsonFilesProvider(TIMESTAMP);
    }

    // ── Parametrized providers ──────────────────────────────────────────────

    static Stream<Arguments> processingModeProvider() throws IOException, URISyntaxException {
        return Stream.of(
            Arguments.of(getJsonFromResource(PROCESSING_MODE, "payload_no_mode.json"),    null),
            Arguments.of(getJsonFromResource(PROCESSING_MODE, "payload_mode_async.json"), "async"),
            Arguments.of(getJsonFromResource(PROCESSING_MODE, "payload_mode_sync.json"),  "sync")
        );
    }

    static Stream<Arguments> messageTypeProvider() throws IOException, URISyntaxException {
        return Stream.of(
            Arguments.of(getJsonFromResource(MESSAGE_TYPE, "payload_no_type.json"),       "text"),
            Arguments.of(getJsonFromResource(MESSAGE_TYPE, "payload_type_chat.json"),     "chat"),
            Arguments.of(getJsonFromResource(MESSAGE_TYPE, "payload_type_embedded.json"), "embedded")
        );
    }

    static Stream<Arguments> roleProvider() throws IOException, URISyntaxException {
        return Stream.of(
            Arguments.of(getJsonFromResource(ROLE, "payload_user_role.json"),      "user"),
            Arguments.of(getJsonFromResource(ROLE, "payload_assistant_role.json"), "assistant"),
            Arguments.of(getJsonFromResource(ROLE, "payload_no_role.json"),        null)
        );
    }

    // ── Core payload tests ──────────────────────────────────────────────────

    @ParameterizedTest(name = "{index}: fileName={0}")
    @MethodSource("allPayloads")
    public void testPayloads(String fileName, String inputJson) throws IOException {
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson, "Transformation failed for file: " + fileName);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode jsonNode = mapper.readTree(resultJson);
        assertNotNull(jsonNode.get("eventId"), "eventId missing in result for file: " + fileName);
    }

    @ParameterizedTest(name = "{index}: fileName={0}")
    @MethodSource("suggestionsPayloads")
    public void testSuggestionsNotEmpty(String fileName, String inputJson) throws IOException {
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode jsonNode = mapper.readTree(resultJson);
        JsonNode suggestionsNode = jsonNode.get("suggestions");

        assertNotNull(suggestionsNode, "suggestions is null for file: " + fileName);
        for (JsonNode item : suggestionsNode) {
            assertFalse(item.get("label").asText().isEmpty(), "suggestion label empty for: " + fileName);
            assertFalse(item.get("type").asText().isEmpty(), "suggestion type empty for: " + fileName);
        }
    }

    @ParameterizedTest(name = "{index}: fileName={0}")
    @MethodSource("sourcesPayloads")
    public void testSourcesNotEmpty(String fileName, String inputJson) throws IOException {
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode jsonNode = mapper.readTree(resultJson);
        JsonNode sourcesNode = jsonNode.get("sources");

        assertNotNull(sourcesNode, "sources is null for file: " + fileName);
        for (JsonNode item : sourcesNode) {
            assertFalse(item.get("label").asText().isEmpty(), "source label empty for: " + fileName);
            assertFalse(item.get("value").asText().isEmpty(), "source value empty for: " + fileName);
            assertFalse(item.get("type").asText().isEmpty(), "source type empty for: " + fileName);
        }
    }

    @ParameterizedTest(name = "{index}: fileName={0}")
    @MethodSource("buttonsPayloads")
    public void testButtonsNotEmpty(String fileName, String inputJson) throws IOException {
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode jsonNode = mapper.readTree(resultJson);
        JsonNode buttonsNode = jsonNode.get("buttons");

        assertNotNull(buttonsNode, "buttons is null for file: " + fileName);
        for (JsonNode item : buttonsNode) {
            assertFalse(item.get("label").asText().isEmpty(), "button label empty for: " + fileName);
            assertFalse(item.get("type").asText().isEmpty(),  "button type empty for: " + fileName);
        }
    }

    @ParameterizedTest(name = "{index}: fileName={0}")
    @MethodSource("itemsPayloads")
    public void testItems(String fileName, String inputJson) throws IOException {
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson, "Transformation failed for file: " + fileName);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode jsonNode = mapper.readTree(resultJson);
        JsonNode itemsNode = jsonNode.get("items");

        if (fileName.contains("no_items")) {
            assertNull(itemsNode, "items should be null for: " + fileName);
        } else {
            assertNotNull(itemsNode, "items is null for file: " + fileName);
            for (JsonNode item : itemsNode) {
                assertFalse(item.get("label").asText().isEmpty(), "item label empty for: " + fileName);
                assertFalse(item.get("type").asText().isEmpty(),  "item type empty for: " + fileName);
            }
        }
    }

    // ── Comprehensive field validation test ─────────────────────────────────

    @Test
    public void testPayloads_allFields() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(PAYLOADS, "payload_all_fields.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);

        // Scalar fields
        validateFields(n, "eventId",        "evt-001");
        validateFields(n, "sessionId",      "sess-abc-123");
        validateFields(n, "userId",         "usr-xyz-456");
        validateFields(n, "traceId",        "trace-111");
        validateFields(n, "conversationId", "conv-999");
        validateFields(n, "role",           "assistant");
        validateFields(n, "timestamp",      "2024-01-15T10:30:00.000Z");
        validateFields(n, "messageType",    "chat");
        validateFields(n, "processingMode", "async");
        validateFields(n, "titleUpper",     "HELLO WORLD");
        validateFields(n, "routeId",        "route-001");
        validateFields(n, "routeVersion",   "1");
        validateFields(n, "optionId",       "option-001");
        validateFields(n, "optionVersion",  "v2");

        // Boolean and integer
        assertFalse(n.get("isPreAuth").asBoolean(), "isPreAuth should be false");
        assertEquals(200, n.get("statusCode").asInt());

        // Arrays
        JsonNode items = n.get("items");
        assertNotNull(items);
        assertEquals(2, items.size());
        assertEquals("First message", items.get(0).get("label").asText());
        assertEquals("text",          items.get(0).get("type").asText());
        assertEquals("item-1",        items.get(0).get("id").asText());

        JsonNode suggestions = n.get("suggestions");
        assertNotNull(suggestions);
        assertEquals(2, suggestions.size());
        assertEquals("Option A", suggestions.get(0).get("label").asText());
        assertEquals("val-a",    suggestions.get(0).get("value").asText());

        JsonNode sources = n.get("sources");
        assertNotNull(sources);
        assertEquals(2, sources.size());
        assertEquals("Docs", sources.get(0).get("label").asText());
        assertEquals("https://example.com/docs", sources.get(0).get("value").asText());
        assertEquals("external-link", sources.get(0).get("type").asText());

        JsonNode buttons = n.get("buttons");
        assertNotNull(buttons);
        assertEquals(2, buttons.size());
        assertEquals("Go Home",  buttons.get(0).get("label").asText());
        assertEquals("navigate", buttons.get(0).get("type").asText());

        // Object
        JsonNode feedback = n.get("feedback");
        assertNotNull(feedback);
        assertEquals("Was this helpful?", feedback.get("label").asText());
        assertTrue(feedback.get("showFeedback").asBoolean());
    }

    @Test
    public void testPayloads_userRole() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(PAYLOADS, "payload_user_role.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        validateFields(n, "role", "user");
        assertNotNull(n.get("items"), "items should be present");
    }

    // ── Specific value tests ────────────────────────────────────────────────

    @Test
    public void testSpecificSuggestions() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(SUGGESTIONS, "payload_with_specific_suggestions.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        JsonNode suggestionsNode = n.get("suggestions");
        assertNotNull(suggestionsNode);

        Map<String, String> expectedLabelToValue = new HashMap<>();
        expectedLabelToValue.put("Feature A overview", "feature-a-overview");
        expectedLabelToValue.put("Feature B guide",    "feature-b-guide");
        expectedLabelToValue.put("Advanced settings",  null);

        for (JsonNode item : suggestionsNode) {
            String label = item.get("label").asText();
            String expectedValue = expectedLabelToValue.get(label);
            if (expectedValue != null) {
                assertEquals(expectedValue, item.get("value").asText());
            }
            assertFalse(item.get("type").asText().isEmpty());
        }
    }

    @Test
    public void testSpecificSources() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(SOURCES, "payload_with_sources_and_metadata.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode sourcesNode = mapper.readTree(resultJson).get("sources");
        assertNotNull(sourcesNode);
        assertEquals(3, sourcesNode.size());

        JsonNode first = sourcesNode.get(0);
        assertEquals("Best Practices",                    first.get("label").asText());
        assertEquals("https://example.com/best-practices", first.get("value").asText());
        assertEquals("external-link",                     first.get("type").asText());
    }

    // ── UpperCaseTransformer test ────────────────────────────────────────────

    @ParameterizedTest(name = "{index}: fileName={0}")
    @MethodSource("customPayloads")
    public void testUpperCaseTransformer(String fileName, String inputJson) throws IOException {
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson, "Transformation failed for file: " + fileName);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        JsonNode titleUpper = n.get("titleUpper");

        assertNotNull(titleUpper, "titleUpper is null for file: " + fileName);
        String value = titleUpper.asText();
        assertFalse(value.isEmpty(), "titleUpper is empty for file: " + fileName);
        assertTrue(value.equals(value.toUpperCase()), "titleUpper should be upper-case for file: " + fileName);
    }

    // ── processingMode ──────────────────────────────────────────────────────

    @ParameterizedTest(name = "{index}: expectedMode={1}")
    @MethodSource("processingModeProvider")
    public void testProcessingMode(String inputJson, String expectedMode) throws IOException {
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        if (expectedMode != null) {
            assertEquals(expectedMode, n.get("processingMode").asText());
        } else {
            assertNull(n.get("processingMode"));
        }
    }

    // ── messageType with default ────────────────────────────────────────────

    @ParameterizedTest(name = "{index}: expectedType={1}")
    @MethodSource("messageTypeProvider")
    public void testMessageType(String inputJson, String expectedType) throws IOException {
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        assertEquals(expectedType, n.get("messageType").asText());
    }

    // ── Context ─────────────────────────────────────────────────────────────

    @Test
    public void testContext() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(CONTEXT, "payload_with_context.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode contextNode = mapper.readTree(resultJson).get("context");

        assertNotNull(contextNode, "context is null");
        assertEquals(2, contextNode.size());
        assertEquals("userPreferences", contextNode.get(0).get("key").asText());
        assertNotNull(contextNode.get(0).get("value"));
    }

    // ── Role transformation ─────────────────────────────────────────────────

    @ParameterizedTest(name = "{index}: expectedRole={1}")
    @MethodSource("roleProvider")
    public void testRoleTransformation(String inputJson, String expectedRole) throws IOException {
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        if (expectedRole != null) {
            assertEquals(expectedRole, n.get("role").asText());
        } else {
            assertNull(n.get("role"));
        }
    }

    // ── Options ─────────────────────────────────────────────────────────────

    @Test
    public void testOptions_present() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(OPTIONS, "payload_with_options.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        validateFields(n, "optionId",      "option-premium");
        validateFields(n, "optionVersion", "v3");
    }

    @Test
    public void testOptions_absent() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(OPTIONS, "payload_without_options.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        assertNull(n.get("optionId"));
        assertNull(n.get("optionVersion"));
    }

    // ── Route ────────────────────────────────────────────────────────────────

    @Test
    public void testRoute_present() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(ROUTE, "payload_with_route.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        validateFields(n, "routeId",      "route-billing");
        validateFields(n, "routeVersion", "2");
    }

    @Test
    public void testRoute_absent() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(ROUTE, "payload_without_route.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        assertNull(n.get("routeId"));
        assertNull(n.get("routeVersion"));
    }

    @Test
    public void testRoute_emptyString() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(ROUTE, "payload_with_empty_route.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        validateFields(n, "routeId",      "");
        validateFields(n, "routeVersion", "");
    }

    // ── isPreAuth (boolean schema) ───────────────────────────────────────────

    @Test
    public void testPreAuth_true() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(PRE_AUTH, "payload_preauth_true.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        assertTrue(n.get("isPreAuth").asBoolean(), "isPreAuth should be true");
    }

    @Test
    public void testPreAuth_false() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(PRE_AUTH, "payload_preauth_false.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        assertFalse(n.get("isPreAuth").asBoolean(), "isPreAuth should be false");
    }

    // ── statusCode (integer schema) ──────────────────────────────────────────

    @Test
    public void testStatusCode_integer() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(STATUS_CODE, "payload_with_status_200.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        validateFields(n, "statusCode", 200);
    }

    @Test
    public void testStatusCode_string() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(STATUS_CODE, "payload_with_status_string.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        validateFields(n, "statusCode", 404);
    }

    @Test
    public void testStatusCode_missing() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(STATUS_CODE, "payload_missing_status.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        assertNull(n.get("statusCode"));
    }

    @Test
    public void testStatusCode_invalid() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(STATUS_CODE, "payload_with_invalid_status.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        assertNull(n.get("statusCode"));
    }

    // ── Timestamp ────────────────────────────────────────────────────────────

    @ParameterizedTest(name = "{index}: fileName={0}")
    @MethodSource("timestampPayloads")
    public void testTimestamp(String fileName, String inputJson) throws IOException {
        String resultJson = transformer.transformJson(inputJson, DEFAULT);
        assertNotNull(resultJson, "Transformation failed for file: " + fileName);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        JsonNode timestampNode = n.get("timestamp");
        assertNotNull(timestampNode, "timestamp is null for: " + fileName);
        assertFalse(timestampNode.asText().isEmpty(), "timestamp is empty for: " + fileName);
    }

    // ── Error scenarios ──────────────────────────────────────────────────────

    @ParameterizedTest(name = "{index}: fileName={0}")
    @MethodSource("errorScenarioPayloads")
    public void testMissingMandatoryFields(String fileName, String inputJson) {
        MissingFieldsException ex = assertThrows(MissingFieldsException.class,
            () -> transformer.transformJson(inputJson, DEFAULT),
            "Expected MissingFieldsException for file: " + fileName);

        String fields = ex.getFields();
        assertTrue(fields.contains("eventId") || fields.contains("sessionId"),
            "Missing field must be eventId or sessionId; got: " + fields);
    }

    // ── Fallback path ────────────────────────────────────────────────────────

    @Test
    public void testFallbackEventId() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(PAYLOADS, "payload_with_fallback.json");
        String resultJson = transformer.transformJson(inputJson, DEFAULT);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);
        assertEquals("evt-fallback-001", n.get("eventId").asText());
    }

    // ── Invalid configType ───────────────────────────────────────────────────

    @Test
    public void testInvalidConfigType() {
        String inputJson = "{\"eventId\": \"test\", \"sessionId\": \"test\"}";
        assertThrows(IllegalArgumentException.class,
            () -> transformer.transformJson(inputJson, "non-existent-config"),
            "Should throw IllegalArgumentException for unknown configType");
    }

    // ── Multi-config: provider-alpha / provider-beta ─────────────────────────

    @Test
    public void testMultiConfig_providerAlpha() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(MULTI_CONFIG, "provider_alpha_event.json");
        String resultJson = transformer.transformJson(inputJson, PROVIDER_ALPHA);
        assertNotNull(resultJson);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);

        validateFields(n, "eventId",    "txn-alpha-999");
        validateFields(n, "eventType",  "transaction.completed");
        validateFields(n, "customerId", "cust-alpha-111");
        validateFields(n, "currency",   "USD");
        validateFields(n, "orderId",    "order-alpha-777");
        validateFields(n, "amount",     4999);
    }

    @Test
    public void testMultiConfig_providerBeta() throws IOException, URISyntaxException {
        String inputJson = getJsonFromResource(MULTI_CONFIG, "provider_beta_event.json");
        String resultJson = transformer.transformJson(inputJson, PROVIDER_BETA);
        assertNotNull(resultJson);

        ObjectMapper mapper = new ObjectMapper();
        JsonNode n = mapper.readTree(resultJson);

        validateFields(n, "eventId",    "txn-beta-888");
        validateFields(n, "eventType",  "payment.success");
        validateFields(n, "customerId", "cust-beta-222");
        validateFields(n, "currency",   "EUR");
        validateFields(n, "orderId",    "order-beta-555");
        validateFields(n, "amount",     2599);
    }

    @Test
    public void testMultiConfig_sameOutputSchema() throws IOException, URISyntaxException {
        String alphaInput = getJsonFromResource(MULTI_CONFIG, "provider_alpha_event.json");
        String betaInput  = getJsonFromResource(MULTI_CONFIG, "provider_beta_event.json");

        ObjectMapper mapper = new ObjectMapper();
        JsonNode alphaResult = mapper.readTree(transformer.transformJson(alphaInput, PROVIDER_ALPHA));
        JsonNode betaResult  = mapper.readTree(transformer.transformJson(betaInput,  PROVIDER_BETA));

        // Both configs produce the same output fields regardless of the different input schema
        assertNotNull(alphaResult.get("eventId"));
        assertNotNull(betaResult.get("eventId"));
        assertNotNull(alphaResult.get("currency"));
        assertNotNull(betaResult.get("currency"));
    }

    // ── Mock-based unit tests ─────────────────────────────────────────────────

    @Test
    public void testTransformJsonWithMockThrowsMissingMandatory() throws Exception {
        String inputJson = "{ \"arrayKey\": [\"value1\", \"value2\"], \"arrayFallback\": [\"fallbackValue1\", \"fallbackValue2\"], " +
                "\"stringKey\": \"stringValue\", \"stringFallback\": \"stringFallbackValue\", " +
                "\"objectKey\": {\"key\": \"objectValue\"}, \"objectFallback\": {\"key\": \"fallbackObjectValue\"} }";

        MissingFieldsException ex = assertThrows(MissingFieldsException.class,
            () -> jsonTransformerWithMockSchema.transformJson(inputJson, DEFAULT));

        assertTrue(ex.getFields().contains("objectFieldWithoutTargetAndMandatory"));
        assertTrue(ex.getFields().contains("arrayFieldWithoutTargetAndMandatory"));
        assertTrue(ex.getFields().contains("stringMandatory"));
    }

    @Test
    public void testTransformJsonWithMock() throws Exception {
        String inputJson = "{ \"arrayKey\": [\"value1\", \"value2\"], \"arrayKey34\" : [\"value1\", \"value2\"],  " +
                "\"arrayFallback\": [\"fallbackValue1\", \"fallbackValue2\"], " +
                "\"stringKey\": \"stringValue\", \"stringKey678\": \"stringValue\", " +
                "\"stringFallback\": \"stringFallbackValue\", " +
                "\"objectKey\": {\"key\": \"objectValue\"}, \"objectKey34\": {\"key\": \"objectValue\"}," +
                "\"objectFallback\": {\"key\": \"fallbackObjectValue\"} }";

        when(transformation.transformWithPaths(any(DocumentContext.class), eq(Arrays.asList("$.arrayKey")), any()))
            .thenReturn(Arrays.asList("transformedValue1", "transformedValue2"));
        when(transformation.transformWithPaths(any(DocumentContext.class), eq(Arrays.asList("$.stringKey")), any()))
            .thenReturn("transformedStringValue");
        when(transformation.transformWithPaths(any(DocumentContext.class), eq(Arrays.asList("$.objectKey.key")), any()))
            .thenReturn("transformedObjectValue");
        when(transformation.transformWithPaths(any(DocumentContext.class), eq(Arrays.asList("$.arrayFallback")), any()))
            .thenReturn(Arrays.asList("fallbackTransformedValue1"));
        when(transformation.transformWithPaths(any(DocumentContext.class), eq(Arrays.asList("$.stringFallback")), any()))
            .thenReturn("fallbackTransformedStringValue");
        when(transformation.transformWithPaths(any(DocumentContext.class), eq(Arrays.asList("$.objectFallback")), any()))
            .thenReturn(Map.of("key", "fallbackTransformedObjectValue"));

        String resultJson = jsonTransformerWithMockSchema.transformJson(inputJson, DEFAULT);

        // Array fields
        assertEquals("[\"value1\",\"value2\"]",                                   extractJsonField(resultJson, "$.arrayFieldWithoutTarget"));
        assertEquals("[\"value3\"]",                                               extractJsonField(resultJson, "$.arrayFieldWithDefault"));
        assertEquals("[{\"nested\":{\"arrayField2\":\"value1\",\"arrayField\":\"value1\"}},{\"nested\":{\"arrayField2\":\"value2\",\"arrayField\":\"value2\"}}]",
                                                                                    extractJsonField(resultJson, "$.arrayFieldWithTarget"));
        assertEquals("[\"transformedValue1\",\"transformedValue2\"]",             extractJsonField(resultJson, "$.arrayTransformedWithoutTarget"));
        assertEquals("[{\"nested\":{\"arrayField\":\"transformedValue1\"}},{\"nested\":{\"arrayField\":\"transformedValue2\"}}]",
                                                                                    extractJsonField(resultJson, "$.arrayTransformedWithTarget"));
        assertEquals("[\"fallbackValue1\",\"fallbackValue2\"]",                   extractJsonField(resultJson, "$.arrayFallbackWithoutTarget"));
        assertEquals("[{\"nested\":{\"arrayField\":\"fallbackValue1\"}},{\"nested\":{\"arrayField\":\"fallbackValue2\"}}]",
                                                                                    extractJsonField(resultJson, "$.arrayFallbackWithTarget"));
        assertEquals("[\"fallbackTransformedValue1\"]",                            extractJsonField(resultJson, "$.arrayFallbackTransformedWithoutTarget"));
        assertEquals("[{\"nested\":{\"arrayField\":\"fallbackTransformedValue1\"}}]",
                                                                                    extractJsonField(resultJson, "$.arrayFallbackTransformedWithTarget"));
        // String fields
        assertEquals("stringValue",                                                extractJsonField(resultJson, "$.stringFieldWithoutTarget"));
        assertEquals("transformedStringValue",                                     extractJsonField(resultJson, "$.stringTransformedWithoutTarget"));
        assertEquals("stringFallbackValue",                                        extractJsonField(resultJson, "$.stringFallbackWithoutTarget"));
        assertEquals("fallbackTransformedStringValue",                             extractJsonField(resultJson, "$.stringFallbackTransformedWithoutTarget"));
        assertEquals("stringwithdefault",                                          extractJsonField(resultJson, "$.stringWithDefaultValue"));

        // Object fields
        assertEquals("{\"nested\":{\"objectField\":\"objectValue\"}}",            extractJsonField(resultJson, "$.objectFieldWithTarget"));
        assertEquals("{\"nested\":{\"objectField\":\"objectFieldWithDefault567\"}}", extractJsonField(resultJson, "$.objectFieldWithDefault"));
        assertEquals("{\"nested\":{\"objectField\":\"transformedObjectValue\"}}",  extractJsonField(resultJson, "$.objectTransformedWithTarget"));
        assertEquals("{\"nested\":{\"objectField\":\"fallbackObjectValue\",\"objectField2\":\"fallbackObjectValue objectValue\"}}",
                                                                                    extractJsonField(resultJson, "$.objectFallbackWithTarget"));
        assertEquals("{\"nested\":{\"objectField\":{\"key\":\"fallbackTransformedObjectValue\"}}}",
                                                                                    extractJsonField(resultJson, "$.objectFallbackTransformedWithTarget"));
    }

    // ── sys_args.separator ──────────────────────────────────────────────────

    @Test
    public void testSeparator() throws Exception {
        String inputJson = "{\"firstName\": \"John\", \"lastName\": \"Doe\", "
                + "\"arrayKey\": [\"v1\"], \"arrayKey34\": [\"v1\"], "
                + "\"stringKey678\": \"x\", \"objectKey34\": {\"key\": \"v\"}}";
        String resultJson = jsonTransformerWithMockSchema.transformJson(inputJson, DEFAULT);
        assertEquals("John,Doe", extractJsonField(resultJson, "$.stringWithSeparator"));
    }

    // ── Array fallback with multiple json_paths ──────────────────────────────

    @Test
    public void testArrayFallbackMultiplePaths() throws Exception {
        String inputJson = "{\"fallbackData\": [\"alpha\", \"beta\"], "
                + "\"arrayKey\": [\"v1\"], \"arrayKey34\": [\"v1\"], "
                + "\"stringKey678\": \"x\", \"objectKey34\": {\"key\": \"v\"}}";
        String resultJson = jsonTransformerWithMockSchema.transformJson(inputJson, DEFAULT);
        assertEquals("[\"alpha\",\"beta\"]", extractJsonField(resultJson, "$.arrayFallbackMultiPath"));
    }

    // ── Integer schema: Long input ───────────────────────────────────────────

    @Test
    public void testIntegerSchemaWithLongValue() throws Exception {
        long longVal = 3000000000L;
        String inputJson = String.format("{\"bigNumber\": %d, "
                + "\"arrayKey\": [\"v1\"], \"arrayKey34\": [\"v1\"], "
                + "\"stringKey678\": \"x\", \"objectKey34\": {\"key\": \"v\"}}", longVal);
        String resultJson = jsonTransformerWithMockSchema.transformJson(inputJson, DEFAULT);
        int expected = (int) longVal;
        assertEquals(expected, (int) JsonPath.parse(resultJson).read("$.integerFromLong", Integer.class));
    }

    // ── transformJson(String) single-config overload ─────────────────────────

    @Test
    public void testTransformJsonSingleConfigOverload_success() throws Exception {
        // jsonTransformerWithMockSchema has exactly one config type ("default")
        String inputJson = "{\"arrayKey\": [\"v1\"], \"arrayKey34\": [\"v1\"], "
                + "\"stringKey678\": \"x\", \"objectKey34\": {\"key\": \"v\"}}";
        String resultJson = jsonTransformerWithMockSchema.transformJson(inputJson);
        assertNotNull(resultJson);
    }

    @Test
    public void testTransformJsonSingleConfigOverload_throwsForMultipleTypes() {
        // transformer (from setUp) has three config types: default, provider-alpha, provider-beta
        String inputJson = "{\"eventId\": \"e1\", \"sessionId\": \"s1\"}";
        assertThrows(IllegalStateException.class,
                () -> transformer.transformJson(inputJson),
                "Should throw when multiple config types are loaded");
    }

    // ── StringObjectTransformer ──────────────────────────────────────────────

    @Test
    public void testStringObjectTransformer_scalarValues() {
        org.json2jsontransformer.transform.StringObjectTransformer t =
                new org.json2jsontransformer.transform.StringObjectTransformer();
        DocumentContext ctx = JsonPath.parse("{\"name\":\"Alice\",\"count\":42,\"active\":true}");
        assertEquals("Alice", t.transformWithPaths(ctx, List.of("$.name"),   null));
        assertEquals("42",    t.transformWithPaths(ctx, List.of("$.count"),  null));
        assertEquals("true",  t.transformWithPaths(ctx, List.of("$.active"), null));
    }

    @Test
    public void testStringObjectTransformer_objectToJsonString() throws Exception {
        org.json2jsontransformer.transform.StringObjectTransformer t =
                new org.json2jsontransformer.transform.StringObjectTransformer();
        DocumentContext ctx = JsonPath.parse("{\"payload\":{\"key\":\"val\",\"num\":1}}");
        Object result = t.transformWithPaths(ctx, List.of("$.payload"), null);
        assertNotNull(result);
        assertTrue(result instanceof String, "Expected JSON string for object input");
        JsonNode parsed = new ObjectMapper().readTree((String) result);
        assertEquals("val", parsed.get("key").asText());
    }

    @Test
    public void testStringObjectTransformer_arrayToJsonString() throws Exception {
        org.json2jsontransformer.transform.StringObjectTransformer t =
                new org.json2jsontransformer.transform.StringObjectTransformer();
        DocumentContext ctx = JsonPath.parse("{\"items\":[\"a\",\"b\",\"c\"]}");
        Object result = t.transformWithPaths(ctx, List.of("$.items"), null);
        assertNotNull(result);
        assertTrue(result instanceof String, "Expected JSON string for array input");
        JsonNode parsed = new ObjectMapper().readTree((String) result);
        assertTrue(parsed.isArray());
        assertEquals(3, parsed.size());
    }

    @Test
    public void testStringObjectTransformer_pathNotFound_returnsNull() {
        org.json2jsontransformer.transform.StringObjectTransformer t =
                new org.json2jsontransformer.transform.StringObjectTransformer();
        DocumentContext ctx = JsonPath.parse("{\"foo\":\"bar\"}");
        assertNull(t.transformWithPaths(ctx, List.of("$.missing"), null));
    }

    @Test
    public void testStringObjectTransformer_multiPath_firstMissing_secondFound() {
        org.json2jsontransformer.transform.StringObjectTransformer t =
                new org.json2jsontransformer.transform.StringObjectTransformer();
        DocumentContext ctx = JsonPath.parse("{\"b\":\"found\"}");
        Object result = t.transformWithPaths(ctx, List.of("$.a", "$.b"), null);
        assertEquals("found", result);
    }

    // ── Utility methods ──────────────────────────────────────────────────────

    private static Stream<Arguments> jsonFilesProvider(String directoryPath) throws URISyntaxException, IOException {
        List<Arguments> testData = new ArrayList<>();
        Path path = Paths.get(Objects.requireNonNull(
            JsonTransformerTest.class.getResource(directoryPath)).toURI());

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(path, "*.json")) {
            for (Path file : stream) {
                String inputJson = new String(Files.readAllBytes(file));
                testData.add(Arguments.of(file.getFileName().toString(), inputJson));
            }
        }
        return testData.stream();
    }

    private static String getJsonFromResource(String directory, String fileName) throws IOException, URISyntaxException {
        String resourcePath = directory + fileName;
        Path filePath = Paths.get(Objects.requireNonNull(
            JsonTransformerTest.class.getResource(resourcePath)).toURI());
        return new String(Files.readAllBytes(filePath));
    }

    private static void validateFields(JsonNode node, String field, String expected) {
        JsonNode fieldNode = node.get(field);
        String actual = fieldNode != null ? fieldNode.asText() : null;
        assertEquals("Field: " + field, expected, actual);
    }

    private static void validateFields(JsonNode node, String field, int expected) {
        JsonNode fieldNode = node.get(field);
        int actual = fieldNode != null ? fieldNode.asInt() : 0;
        Assert.assertEquals("Field: " + field, expected, actual);
    }

    private static void validateJson(JsonNode node, String field, String expectedJson) {
        JsonNode actual = node.get(field);
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode expected = expectedJson == null ? null : mapper.readTree(expectedJson);
            assertEquals(expected, actual);
        } catch (IOException e) {
            throw new RuntimeException("Failed to parse expected JSON: " + e.getMessage());
        }
    }

    private String extractJsonField(String json, String jsonPath) {
        DocumentContext context = JsonPath.parse(json);
        Object result = context.read(jsonPath);
        if (result instanceof String) {
            return (String) result;
        }
        ObjectMapper mapper = new ObjectMapper();
        try {
            return mapper.writeValueAsString(result);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize field at path: " + jsonPath, e);
        }
    }

    private Map<String, List<JsonTransformerConfig>> createMockConfigs() throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        InputStream inputStream = getClass().getClassLoader().getResourceAsStream("mock_config.json");
        JsonTransformerConfig[] configs = mapper.readValue(inputStream, JsonTransformerConfig[].class);
        return Map.of(DEFAULT, Arrays.asList(configs));
    }

    private Map<String, Transformation> createMockTransformationCache() {
        Map<String, Transformation> cache = new HashMap<>();
        cache.put("org.json2jsontransformer.transform.TransformationImpl",         transformation);
        cache.put("org.json2jsontransformer.transform.FallbackTransformationImpl", transformation);
        return cache;
    }
}
