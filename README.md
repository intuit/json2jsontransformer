# json2jsontransformer

A lightweight, config-driven Java library for transforming one JSON structure into another using [JSONPath](https://github.com/json-path/JsonPath) expressions and pluggable custom transformation logic.

No code changes are needed to add new field mappings — everything is driven by simple JSON config files.

---

## Table of contents

- [How it works](#how-it-works)
- [Quickstart](#quickstart)
- [Providing your own config (library consumers)](#providing-your-own-config-library-consumers)
- [Config format reference](#config-format-reference)
  - [Schema types](#schema-types)
  - [Fallbacks](#fallbacks)
  - [Default values](#default-values)
  - [Custom transformers](#custom-transformers)
  - [Nested target fields](#nested-target-fields)
- [Custom transformer guide](#custom-transformer-guide)
- [Multi-config example: normalising two webhook formats](#multi-config-example-normalising-two-webhook-formats)
- [Running the tests](#running-the-tests)

---

## How it works

```
src/main/resources/
  config/
    <configType>/          ← one subdirectory per config type
      *.json               ← one or more JSON config files
```

At startup, `JsonSchemaLoader` scans every subdirectory under `config/` and registers it as a named **config type**. At runtime you call `transformJson(inputJson, "configType")` to apply those mappings.

Each config file declares a list of output fields. For every field you specify:

- which JSONPath(s) to read from the input
- the output type (`string`, `array`, `object`, `boolean`, `integer`)
- optional fallback paths tried when the primary path is absent
- an optional default value used when everything else returns null
- an optional custom transformation class for complex logic

---

## Quickstart

**1. Add the dependency** (Maven):

```xml
<dependency>
    <groupId>org.json2jsontransformer</groupId>
    <artifactId>json2jsontransformer</artifactId>
    <version>1.0.0</version>
</dependency>
```

**2. Create a config file** at `src/main/resources/config/default/my_config.json`:

```json
{
  "parser_configs": [
    {
      "field_name": "userId",
      "is_mandatory": true,
      "target_schema": {
        "type": "string",
        "mappings": [{ "json_paths": ["$.user.id"] }]
      }
    },
    {
      "field_name": "email",
      "is_mandatory": false,
      "target_schema": {
        "type": "string",
        "mappings": [{ "json_paths": ["$.user.email"] }]
      }
    }
  ]
}
```

**3. Transform JSON in code**:

```java
JsonTransformer transformer = new JsonTransformer(new JsonSchemaLoader());

String inputJson = "{\"user\": {\"id\": \"u-001\", \"email\": \"alex@example.com\"}}";
String outputJson = transformer.transformJson(inputJson, "default");
// → {"userId":"u-001","email":"alex@example.com"}
```

---

## Providing your own config (library consumers)

The library JAR ships with **no bundled configs**. You supply the config files that
describe your own field mappings. There are three ways to do this.

### Option 1 — Default classpath convention (recommended)

Place your config files under `src/main/resources/config/<configType>/` in your project.
`JsonSchemaLoader` scans `config/` on the classpath automatically:

```
my-project/
  src/main/resources/
    config/
      orders/
        order_config.json    ← configType "orders"
      users/
        user_config.json     ← configType "users"
```

```java
JsonSchemaLoader loader = new JsonSchemaLoader();          // scans classpath "config/"
JsonTransformer  transformer = new JsonTransformer(loader);

String output = transformer.transformJson(inputJson, "orders");
```

### Option 2 — Custom classpath path

If you want to keep your configs under a different classpath directory (e.g. to avoid
collisions with other libraries):

```
src/main/resources/
  my-app/configs/
    payments/
      payment_config.json
```

```java
JsonSchemaLoader loader = new JsonSchemaLoader("my-app/configs/");
JsonTransformer  transformer = new JsonTransformer(loader);

String output = transformer.transformJson(inputJson, "payments");
```

### Option 3 — Absolute file-system path

Useful when configs are managed outside the JAR — for example in a Docker volume,
Kubernetes ConfigMap mount, or a shared config-management directory:

```java
Path configDir = Paths.get("/etc/my-app/configs");
// or: Path configDir = Paths.get(System.getenv("CONFIG_DIR"));

JsonSchemaLoader loader = new JsonSchemaLoader(configDir);
JsonTransformer  transformer = new JsonTransformer(loader);

String output = transformer.transformJson(inputJson, "orders");
```

The directory must contain immediate subdirectories whose names become the config-type
strings:

```
/etc/my-app/configs/
  orders/
    order_config.json     ← configType "orders"
  users/
    user_config.json      ← configType "users"
```

---

## Config format reference

### Top-level structure

```json
{
  "parser_configs": [ ... ]
}
```

Each entry in `parser_configs` maps to one field in the output JSON.

```json
{
  "field_name":    "outputFieldName",
  "is_mandatory":  true,
  "target_schema": { ... }
}
```

| Field | Type | Description |
|---|---|---|
| `field_name` | string | Name of the output field |
| `is_mandatory` | boolean | Throw `MissingFieldsException` if no value can be resolved |
| `target_schema` | object | How to extract and transform the value |

---

### Schema types

#### `string`

Extracts a scalar value. Multiple `json_paths` are concatenated with a separator (default `" "`).

```json
{
  "field_name": "fullName",
  "target_schema": {
    "type": "string",
    "mappings": [
      { "json_paths": ["$.firstName", "$.lastName"] }
    ]
  }
}
```

#### `array`

Extracts multiple values and optionally organises them into objects using `target_field`.

```json
{
  "field_name": "suggestions",
  "target_schema": {
    "type": "array",
    "mappings": [
      { "target_field": "label", "json_paths": ["$.items[*].label"] },
      { "target_field": "value", "json_paths": ["$.items[*].value"] }
    ]
  }
}
```

Output: `[{"label":"Option A","value":"val-a"}, ...]`

#### `object`

Builds a nested object. Each mapping contributes a field to the result object via `target_field`.

```json
{
  "field_name": "metadata",
  "target_schema": {
    "type": "object",
    "mappings": [
      { "target_field": "source", "json_paths": ["$.meta.src"] },
      { "target_field": "version", "json_paths": ["$.meta.ver"] }
    ]
  }
}
```

#### `boolean`

Reads `true` / `false` (as boolean or string).

```json
{
  "field_name": "isActive",
  "target_schema": {
    "type": "boolean",
    "default_value": "false",
    "mappings": [{ "json_paths": ["$.active"] }]
  }
}
```

#### `integer`

Reads an integer (also handles numeric strings like `"404"`).

```json
{
  "field_name": "statusCode",
  "target_schema": {
    "type": "integer",
    "mappings": [{ "json_paths": ["$.status"] }]
  }
}
```

---

### Fallbacks

When the primary path is absent, fallbacks are tried in order.

```json
{
  "field_name": "eventId",
  "target_schema": {
    "type": "string",
    "mappings": [
      {
        "json_paths": ["$.eventId"],
        "fallbacks": [
          { "json_paths": ["$.id"] },
          { "json_paths": ["$.transactionId"] }
        ]
      }
    ]
  }
}
```

---

### Default values

Returned when all paths and fallbacks resolve to null.

```json
{
  "field_name": "messageType",
  "target_schema": {
    "type": "string",
    "default_value": "text",
    "mappings": [{ "json_paths": ["$.messageType"] }]
  }
}
```

For `object` type, `default_value` must be a JSON string:

```json
"default_value": "{\"source\":\"unknown\",\"version\":\"v0\"}"
```

---

### Custom transformers

Reference a custom transformer class by its fully-qualified name in `transformation_class`.

```json
{
  "field_name": "normalizedCurrency",
  "target_schema": {
    "type": "string",
    "mappings": [
      {
        "json_paths": ["$.currencyCode"],
        "transformation_class": "org.json2jsontransformer.transform.UpperCaseTransformer"
      }
    ]
  }
}
```

Extra parameters can be passed via `sys_args`:

```json
{
  "json_paths": ["$.firstName", "$.lastName"],
  "sys_args": { "separator": ", " }
}
```

---

### Nested target fields

Use dot notation in `target_field` to write into nested objects.

```json
{
  "target_field": "address.city",
  "json_paths": ["$.location.city"]
}
```

Output: `{"address": {"city": "London"}}`

---

## Custom transformer guide

Implement the `Transformation` interface:

```java
public interface Transformation {
    Object transformWithPaths(DocumentContext context, List<String> jsonPaths, Map<String, Object> sysArgs);
}
```

### Example: UpperCaseTransformer

```java
package com.example.transform;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.PathNotFoundException;
import org.json2jsontransformer.transform.Transformation;

import java.util.List;
import java.util.Map;

public class UpperCaseTransformer implements Transformation {

    @Override
    public Object transformWithPaths(DocumentContext context, List<String> jsonPaths, Map<String, Object> sysArgs) {
        for (String path : jsonPaths) {
            try {
                Object value = context.read(path);
                if (value != null) {
                    return value.toString().toUpperCase();
                }
            } catch (PathNotFoundException ignored) {}
        }
        return null;
    }
}
```

Reference it in the config:

```json
{
  "json_paths": ["$.currencyCode"],
  "transformation_class": "com.example.transform.UpperCaseTransformer"
}
```

> **Tip**: Transformers are instantiated once via their no-arg constructor and cached. Keep them stateless.

---

## Multi-config example: normalising two webhook formats

A common real-world need: two external services send events in completely different JSON shapes, but you want a single normalised output schema.

### Directory layout

```
config/
  provider-alpha/
    event_config.json
  provider-beta/
    event_config.json
```

### Provider Alpha event (input)

```json
{
  "id": "txn-alpha-999",
  "event": "transaction.completed",
  "payload": {
    "customerId": "cust-alpha-111",
    "amount": 4999,
    "currencyCode": "usd",
    "meta": { "orderId": "order-alpha-777" }
  }
}
```

### Provider Beta event (input)

```json
{
  "eventType": "payment.success",
  "data": {
    "transactionId": "txn-beta-888",
    "buyer": { "id": "cust-beta-222" },
    "total": { "value": 2599, "currency": "eur" },
    "externalRef": "order-beta-555"
  }
}
```

### Normalised output (both produce the same shape)

```json
{
  "eventId":    "txn-alpha-999",
  "eventType":  "transaction.completed",
  "customerId": "cust-alpha-111",
  "amount":     4999,
  "currency":   "USD",
  "orderId":    "order-alpha-777"
}
```

### Config for Provider Alpha (`config/provider-alpha/event_config.json`)

```json
{
  "parser_configs": [
    { "field_name": "eventId",    "is_mandatory": true,  "target_schema": { "type": "string",  "mappings": [{ "json_paths": ["$.id"] }] } },
    { "field_name": "eventType",  "is_mandatory": true,  "target_schema": { "type": "string",  "mappings": [{ "json_paths": ["$.event"] }] } },
    { "field_name": "customerId", "is_mandatory": false, "target_schema": { "type": "string",  "mappings": [{ "json_paths": ["$.payload.customerId"] }] } },
    { "field_name": "amount",     "is_mandatory": false, "target_schema": { "type": "integer", "mappings": [{ "json_paths": ["$.payload.amount"] }] } },
    { "field_name": "currency",   "is_mandatory": false, "target_schema": { "type": "string",  "mappings": [{ "json_paths": ["$.payload.currencyCode"], "transformation_class": "org.json2jsontransformer.transform.UpperCaseTransformer" }] } },
    { "field_name": "orderId",    "is_mandatory": false, "target_schema": { "type": "string",  "mappings": [{ "json_paths": ["$.payload.meta.orderId"] }] } }
  ]
}
```

### Java usage

```java
JsonTransformer transformer = new JsonTransformer(new JsonSchemaLoader());

// Route each event to its config type
String configType = determineProvider(incomingEvent); // "provider-alpha" or "provider-beta"
String normalised = transformer.transformJson(incomingEvent, configType);
```

---

## Running the tests

```bash
mvn test
```

Tests cover all five schema types (`string`, `array`, `object`, `boolean`, `integer`), fallback paths, default values, mandatory field enforcement, custom transformers, and multi-config routing.
