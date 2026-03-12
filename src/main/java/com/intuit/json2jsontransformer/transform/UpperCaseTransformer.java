package com.intuit.json2jsontransformer.transform;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.PathNotFoundException;
import lombok.extern.slf4j.Slf4j;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * Example custom transformer that converts the first resolved string value to upper case.
 *
 * <p>Use this as a starting point to build your own transformers. Implement {@link Transformation},
 * add a public no-arg constructor, and reference the class by its fully-qualified name in the
 * config's {@code transformation_class} field.
 *
 * <pre>
 * {
 *   "field_name": "normalizedCurrency",
 *   "target_schema": {
 *     "type": "string",
 *     "mappings": [
 *       {
 *         "json_paths": ["$.currencyCode"],
 *         "transformation_class": "com.intuit.json2jsontransformer.transform.UpperCaseTransformer"
 *       }
 *     ]
 *   }
 * }
 * </pre>
 *
 * <p>Given {@code {"currencyCode": "usd"}}, the output field {@code normalizedCurrency} will
 * be {@code "USD"}.
 */
@Slf4j
public class UpperCaseTransformer implements Transformation, Serializable {

    @Override
    public Object transformWithPaths(DocumentContext context, List<String> jsonPaths, Map<String, Object> sysArgs) {
        for (String path : jsonPaths) {
            try {
                Object value = context.read(path);
                if (value != null) {
                    return value.toString().toUpperCase();
                }
            } catch (PathNotFoundException ignored) {
                // try the next path
            } catch (Exception e) {
                log.warn("UpperCaseTransformer: error reading path='{}'; exception={}", path, e.getClass().getSimpleName());
            }
        }
        log.debug("UpperCaseTransformer: no value found for paths={}", jsonPaths);
        return null;
    }
}
