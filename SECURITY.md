# Security Policy

## Reporting a Vulnerability

If you discover a security vulnerability in json2jsontransformer, please report it responsibly.

**Do not open a public GitHub issue for security vulnerabilities.**

Instead, please use [GitHub's private vulnerability reporting](https://github.com/intuit/json2jsontransformer/security/advisories/new) and include:

- A description of the vulnerability
- Steps to reproduce the issue
- Any relevant logs or configuration snippets
- Your assessment of the severity

We will acknowledge receipt within 48 hours and aim to provide a fix or mitigation plan within 7 days.

## Supported Versions

| Version | Supported |
|---------|-----------|
| 1.x     | Yes       |

## Security Best Practices

When using json2jsontransformer in your projects:

1. **Keep the dependency updated** — check [Maven Central](https://central.sonatype.com/artifact/com.intuit.json2jsontransformer/json2jsontransformer) regularly for new releases that include dependency updates.
2. **Review config files** — transformation config JSON files are loaded from the classpath; ensure they do not contain sensitive path patterns or credentials.
3. **Validate input JSON** — the library does not sanitize input; validate and sanitize JSON payloads before passing them to `JsonTransformer.transformJson()`.
4. **Custom transformers** — transformation classes are loaded by fully-qualified class name via reflection; only reference trusted classes in `transformation_class` config fields.
