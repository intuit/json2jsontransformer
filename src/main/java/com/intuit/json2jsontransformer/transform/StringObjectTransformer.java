package com.intuit.json2jsontransformer.transform;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.PathNotFoundException;
import lombok.extern.slf4j.Slf4j;
import com.intuit.json2jsontransformer.utils.ProcessorUtils;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * Reads the first non-null value from the provided JSON paths and converts it to a string.
 *
 * <ul>
 *   <li>Strings, Numbers, and Booleans are returned via {@link Object#toString()}</li>
 *   <li>Objects and Arrays are serialized to a compact JSON string</li>
 * </ul>
 *
 * <p>Useful when a field may be either a plain scalar or a nested JSON object and
 * you want to normalise it to a consistent string representation in the output.
 *
 * <pre>
 * {
 *   "json_paths": ["$.payload.data"],
 *   "transformation_class": "com.intuit.json2jsontransformer.transform.StringObjectTransformer"
 * }
 * </pre>
 */
@Slf4j
public class StringObjectTransformer implements Transformation, Serializable {

    @Override
    public Object transformWithPaths(DocumentContext context, List<String> jsonPaths, Map<String, Object> sysArgs) {
        for (String path : jsonPaths) {
            try {
                Object value = context.read(path);
                if (value != null) {
                    return ProcessorUtils.getValueString(value);
                }
            } catch (PathNotFoundException ignored) {
                // try the next path
            } catch (Exception e) {
                log.warn("StringObjectTransformer: error reading path='{}'; exception={}", path, e.getClass().getSimpleName());
            }
        }
        log.debug("StringObjectTransformer: no value found for paths={}", jsonPaths);
        return null;
    }
}
