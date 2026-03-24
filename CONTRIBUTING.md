# Contributing to json2jsontransformer

Thank you for your interest in contributing! This guide covers everything you need to get started.

## Table of Contents

- [Code of Conduct](#code-of-conduct)
- [Getting Started](#getting-started)
- [How to Contribute](#how-to-contribute)
- [Development Setup](#development-setup)
- [Running Tests](#running-tests)
- [Submitting a Pull Request](#submitting-a-pull-request)
- [Coding Standards](#coding-standards)

---

## Code of Conduct

This project follows the [Contributor Covenant Code of Conduct](https://www.contributor-covenant.org/version/2/1/code_of_conduct/).
Please be respectful and inclusive in all interactions.

---

## Getting Started

1. **Fork** the repository on GitHub
2. **Clone** your fork locally:
   ```bash
   git clone git@github.com:<your-username>/json2jsontransformer.git
   cd json2jsontransformer
   ```
3. **Add the upstream remote**:
   ```bash
   git remote add upstream git@github.com:intuit/json2jsontransformer.git
   ```

---

## How to Contribute

- **Bug reports** — Open a GitHub Issue with steps to reproduce, expected behaviour, and actual behaviour.
- **Feature requests** — Open a GitHub Issue describing the use case and proposed API.
- **Code changes** — Fork → branch → PR (see below).
- **Documentation** — README improvements and Javadoc fixes are always welcome.

---

## Development Setup

**Prerequisites:**
- Java 11+ (`export JAVA_HOME=$(/usr/libexec/java_home -v 11)` on macOS)
- Maven 3.6+

**Build the project:**
```bash
mvn clean install
```

**Build the fat JAR:**
```bash
mvn clean package
```

---

## Running Tests

```bash
mvn clean test
```

All pull requests must pass the full test suite. New features or bug fixes should include corresponding test cases in `JsonTransformerTest.java`.

---

## Submitting a Pull Request

1. Sync your fork with upstream:
   ```bash
   git fetch upstream
   git checkout main
   git merge upstream/main
   ```
2. Create a feature branch:
   ```bash
   git checkout -b feature/my-change
   ```
3. Make your changes and commit with a clear message:
   ```bash
   git commit -m "Add support for XYZ"
   ```
4. Push and open a PR against `main`:
   ```bash
   git push origin feature/my-change
   ```
5. Fill in the PR description explaining **what** changed and **why**.

The CI workflow will automatically run tests against Java 11, 17, and 21.

---

## Coding Standards

- Follow existing code style (4-space indentation, standard Java conventions)
- Use Lombok annotations (`@Getter`, `@Slf4j`) consistently — avoid `@Data` on library-facing classes
- Add `@JsonIgnoreProperties(ignoreUnknown = true)` to any new config POJOs
- Prefer `LinkedHashMap` over `HashMap` when field order in JSON output matters
- Write Javadoc for all public classes and methods
- Do not introduce new dependencies without discussion in a GitHub Issue first

---

## License

By contributing, you agree that your contributions will be licensed under the [Apache License 2.0](LICENSE).
