package com.intuit.json2jsontransformer.transform;

import com.jayway.jsonpath.DocumentContext;

import java.util.List;
import java.util.Map;

/**
 * Plugin interface for custom field transformations.
 *
 * <p>Implement this interface to create a custom transformer and reference it by fully-qualified
 * class name in your config's {@code transformation_class} field. The transformer is instantiated
 * once via its no-arg constructor and cached for reuse.
 *
 * <pre>
 * {
 *   "json_paths": ["$.title"],
 *   "transformation_class": "com.example.MyTransformer"
 * }
 * </pre>
 */
public interface Transformation {
    /**
     * Transforms values found at the given JSON paths.
     *
     * @param context   the full input document context to read from
     * @param jsonPaths the list of JSONPath expressions to evaluate
     * @param sysArgs   optional key/value arguments from the config's {@code sys_args} block
     * @return the transformed result, or {@code null} if no value could be produced. For {@code integer}
     *         and {@code boolean} mappings return an {@code Integer}/{@code Long} or a {@code Boolean}
     *         (numeric / {@code "true"}/{@code "false"} Strings are also accepted); anything else is
     *         treated as no value
     */
    Object transformWithPaths(DocumentContext context, List<String> jsonPaths, Map<String, Object> sysArgs);
}
