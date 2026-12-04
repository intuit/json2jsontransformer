package com.intuit.json2jsontransformer.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** boolean strings match "true"/"false" in any casing and nothing else. */
public class ProcessorUtilsTest {

    @ParameterizedTest
    @ValueSource(strings = {"true", "TRUE", "True", "tRuE", "trUE"})
    public void testTrueInAnyCase(String input) {
        assertEquals(Boolean.TRUE, ProcessorUtils.convertStringToBoolean(input));
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "FALSE", "False", "fAlSe", "falSE"})
    public void testFalseInAnyCase(String input) {
        assertEquals(Boolean.FALSE, ProcessorUtils.convertStringToBoolean(input));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", " true", "true ", "\ttrue", "tru", "truee", "t", "f", "yes", "no", "on", "off",
            "1", "0", "null", "truefalse", "true,false",
            "falſe",          // Unicode long s must not pass for 's'
            "TRUE\u0000"})
    public void testEverythingElseIsNull(String input) {
        assertNull(ProcessorUtils.convertStringToBoolean(input), "input=[" + input + "]");
    }

    @Test
    public void testNullInputIsNull() {
        assertNull(ProcessorUtils.convertStringToBoolean(null));
    }
}
