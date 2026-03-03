package org.json2jsontransformer.exceptions;

import lombok.Getter;

import java.util.List;

/**
 * Thrown when one or more fields marked {@code is_mandatory: true} in the config
 * cannot be resolved from the input JSON.
 */
@Getter
public class MissingFieldsException extends RuntimeException {

    private final List<String> fields;

    public MissingFieldsException(List<String> fields) {
        super("Missing mandatory fields: " + fields);
        this.fields = fields;
    }

    /** Returns the missing field names as a formatted string, e.g. {@code "[ eventId, sessionId ]"}. */
    public String getFields() {
        return "[ " + String.join(", ", fields) + " ]";
    }
}
