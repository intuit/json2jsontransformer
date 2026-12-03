package com.intuit.json2jsontransformer;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.stream.Collectors;

import static com.intuit.json2jsontransformer.TypedTransformationClassTest.CLASS_NAME;
import static com.intuit.json2jsontransformer.TypedTransformationClassTest.mapping;
import static com.intuit.json2jsontransformer.TypedTransformationClassTest.oneField;
import static com.intuit.json2jsontransformer.TypedTransformationClassTest.run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * what the integer/boolean handlers log. Messages must name the class and field but
 * never the value (the repo logs exception class names only, to keep payload data out of logs).
 */
public class TransformationLoggingTest {

    private static final String SECRET = "s3cr3t-payload-value";

    private ListAppender<ILoggingEvent> appender;
    private Logger logger;

    @BeforeEach
    public void attachAppender() {
        logger = (Logger) LoggerFactory.getLogger(JsonTransformer.class);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    public void detachAppender() {
        logger.detachAppender(appender);
    }

    private List<String> warnings() {
        return appender.list.stream()
                .filter(e -> e.getLevel() == Level.WARN)
                .map(ILoggingEvent::getFormattedMessage)
                .collect(Collectors.toList());
    }

    private long warningsContaining(String text) {
        return warnings().stream().filter(m -> m.contains(text)).count();
    }

    // ── unusable class result: one WARN naming class and field, never the value ──────────────

    @Test
    public void testIntegerUnusableClassResult_warnsOnceWithClassAndField_notTheValue() throws Exception {
        run(oneField("amount", false, "integer", mapping("$.v", CLASS_NAME), null), (c, p, a) -> SECRET, "{\"v\":1}");
        assertEquals(1, warningsContaining("cannot be used as integer"), warnings().toString());
        String msg = warnings().stream().filter(m -> m.contains("cannot be used as integer")).findFirst().get();
        assertTrue(msg.contains(CLASS_NAME) && msg.contains("amount"), msg);
        assertFalse(warnings().toString().contains(SECRET), "value leaked into logs: " + warnings());
    }

    @Test
    public void testBooleanUnusableClassResult_warnsOnceWithClassAndField_notTheValue() throws Exception {
        run(oneField("active", false, "boolean", mapping("$.v", CLASS_NAME), null), (c, p, a) -> SECRET, "{\"v\":1}");
        assertEquals(1, warningsContaining("cannot be used as boolean"), warnings().toString());
        String msg = warnings().stream().filter(m -> m.contains("cannot be used as boolean")).findFirst().get();
        assertTrue(msg.contains(CLASS_NAME) && msg.contains("active"), msg);
        assertFalse(warnings().toString().contains(SECRET), "value leaked into logs: " + warnings());
    }

    @Test
    public void testNullAndUsableClassResults_doNotWarnAboutUnusableResult() throws Exception {
        run(oneField("n", false, "integer", mapping("$.v", CLASS_NAME), null), (c, p, a) -> null, "{\"v\":1}");
        run(oneField("n", false, "integer", mapping("$.v", CLASS_NAME), null), (c, p, a) -> 5, "{\"v\":1}");
        run(oneField("b", false, "boolean", mapping("$.v", CLASS_NAME), null), (c, p, a) -> null, "{\"v\":1}");
        run(oneField("b", false, "boolean", mapping("$.v", CLASS_NAME), null), (c, p, a) -> "TRUE", "{\"v\":1}");
        assertEquals(0, warningsContaining("cannot be used as"), warnings().toString());
    }

    @Test
    public void testThrowingClass_logsClassNameAndExceptionType_notTheMessage() throws Exception {
        run(oneField("n", false, "integer", mapping("$.v", CLASS_NAME), null), (c, p, a) -> {
            throw new IllegalStateException(SECRET);
        }, "{\"v\":1}");
        assertEquals(1, warningsContaining("Transformation failed for class='" + CLASS_NAME + "'"), warnings().toString());
        assertTrue(warnings().toString().contains("IllegalStateException"));
        assertFalse(warnings().toString().contains(SECRET), "exception message leaked into logs: " + warnings());
    }

    // ── Long overflow: same warning from the plain read and from a class result ───────────────

    @Test
    public void testLongOverflow_warnsOnPlainReadAndOnClassResult() throws Exception {
        run(oneField("n", false, "integer", mapping("$.v", null), null), null, "{\"v\":3000000000}");
        assertEquals(1, warningsContaining("overflows int range for field='n'"), warnings().toString());

        appender.list.clear();
        run(oneField("n", false, "integer", mapping("$.v", CLASS_NAME), null), (c, p, a) -> 3000000000L, "{\"v\":1}");
        assertEquals(1, warningsContaining("overflows int range for field='n'"), warnings().toString());
    }

    // ── Plain reads (no class): messages unchanged ─────────────────────────────────────────────

    @Test
    public void testPlainIntegerJunkString_logsCannotParseWithPath() throws Exception {
        run(oneField("n", false, "integer", mapping("$.v", null), null), null, "{\"v\":\"abc\"}");
        assertEquals(1, warningsContaining("Cannot parse integer from path=$.v; field=n"), warnings().toString());
        assertEquals(0, warningsContaining("cannot be used as"), warnings().toString());
    }

    @Test
    public void testPlainMissingPath_logsPathNotFound() throws Exception {
        run(oneField("n", false, "integer", mapping("$.missing", null), null), null, "{}");
        assertEquals(1, warningsContaining("Path not found: $.missing; field=n"), warnings().toString());
    }

    @Test
    public void testPlainMissingOptionalPaths_logOneWarningPerPath() throws Exception {
        run(oneField("n", false, "string", "{\"json_paths\":[\"$.a\",\"$.b\"]}", null), null, "{}");
        assertEquals(1, warningsContaining("Path not found: '$.a'"), warnings().toString());
        assertEquals(1, warningsContaining("Path not found: '$.b'"), warnings().toString());
    }
}
