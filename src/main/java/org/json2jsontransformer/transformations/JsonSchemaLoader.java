package org.json2jsontransformer.transformations;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.json2jsontransformer.JsonTransformer;
import org.json2jsontransformer.config.FallbackConfig;
import org.json2jsontransformer.config.JsonTransformerConfig;
import org.json2jsontransformer.config.SchemaMapping;
import org.json2jsontransformer.transform.Transformation;

import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Loads JSON transformation configs at startup and makes them available to {@link JsonTransformer}.
 *
 * <h2>Config directory layout</h2>
 * <pre>
 * &lt;base&gt;/
 *   default/
 *     main_config.json      ← configType "default"
 *   orders/
 *     order_config.json     ← configType "orders"
 * </pre>
 * Every immediate subdirectory becomes a named config type. Multiple JSON files per
 * directory are supported and merged into a single list for that config type.
 *
 * <h2>Constructor options</h2>
 * <ul>
 *   <li>{@link #JsonSchemaLoader()} — scans {@code config/} on the classpath (default convention).</li>
 *   <li>{@link #JsonSchemaLoader(String)} — scans a custom classpath path, e.g. {@code "my-app/configs/"}.</li>
 *   <li>{@link #JsonSchemaLoader(Path)} — loads from an absolute file-system directory.</li>
 * </ul>
 *
 * <p>Transformation classes referenced in configs are instantiated once and cached for reuse.
 */
@Slf4j
@Getter
public class JsonSchemaLoader implements Serializable {

    public static final String DEFAULT_CONFIG_PATH = "config/";

    private final ObjectMapper mapper;
    private Map<String, List<JsonTransformerConfig>> configsMap;
    private Map<String, Transformation> transformationCache;

    // ── Constructors ─────────────────────────────────────────────────────────

    /**
     * Scans {@code config/} on the classpath (default convention).
     *
     * <p>Place your configs under {@code src/main/resources/config/<configType>/} and they
     * will be picked up automatically.
     *
     * @throws IllegalStateException if the classpath path is syntactically invalid
     * @throws UncheckedIOException  if config files cannot be read
     */
    public JsonSchemaLoader() {
        this(DEFAULT_CONFIG_PATH);
    }

    /**
     * Scans a custom classpath path.
     *
     * <pre>{@code
     * // configs live at src/main/resources/my-app/configs/<configType>/
     * JsonSchemaLoader loader = new JsonSchemaLoader("my-app/configs/");
     * }</pre>
     *
     * @param classpathBasePath path relative to the classpath root, ending with {@code /}
     * @throws IllegalStateException if the classpath path is syntactically invalid
     * @throws UncheckedIOException  if config files cannot be read
     */
    public JsonSchemaLoader(String classpathBasePath) {
        this.mapper = new ObjectMapper();
        this.configsMap = new HashMap<>();
        this.transformationCache = new HashMap<>();
        try {
            loadJsonSchemasFromClasspath(classpathBasePath);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(
                    "Invalid classpath path '" + classpathBasePath + "': " + e.getMessage(), e);
        } catch (IOException e) {
            throw new UncheckedIOException(
                    "Failed to load configs from classpath path: " + classpathBasePath, e);
        }
        cacheTransformations();
    }

    /**
     * Loads configs from an absolute file-system directory.
     *
     * <p>Useful when configs live outside the application JAR — for example in a Docker
     * volume or a config-management directory:
     *
     * <pre>{@code
     * JsonSchemaLoader loader = new JsonSchemaLoader(Paths.get("/etc/myapp/configs"));
     * }</pre>
     *
     * @param configDirectory directory whose immediate subdirectories are config types
     * @throws IllegalArgumentException if the directory does not exist
     * @throws UncheckedIOException     if config files cannot be read
     */
    public JsonSchemaLoader(Path configDirectory) {
        this.mapper = new ObjectMapper();
        this.configsMap = new HashMap<>();
        this.transformationCache = new HashMap<>();
        try {
            loadJsonSchemasFromFileSystem(configDirectory);
        } catch (IOException e) {
            throw new UncheckedIOException(
                    "Failed to load configs from directory: " + configDirectory, e);
        }
        cacheTransformations();
    }

    // ── Classpath loading ────────────────────────────────────────────────────

    private void loadJsonSchemasFromClasspath(String basePath) throws URISyntaxException, IOException {
        URL baseUrl = JsonTransformer.class.getClassLoader().getResource(basePath);
        if (baseUrl == null) {
            log.warn("No config directory found on classpath at '{}'. "
                    + "Provide your own configs under src/main/resources/{} "
                    + "or use JsonSchemaLoader(String) / JsonSchemaLoader(Path) "
                    + "to specify a custom location.", basePath, basePath);
            return;
        }

        URI baseUri = baseUrl.toURI();
        List<String> configTypes = listClasspathSubdirectories(baseUri, basePath);

        if (configTypes.isEmpty()) {
            log.warn("No config subdirectories found under '{}'", basePath);
        }

        for (String configType : configTypes) {
            String configTypePath = basePath + configType + "/";
            loadConfigsForClasspathType(configType, configTypePath);
        }
    }

    private List<String> listClasspathSubdirectories(URI baseUri, String basePath) throws IOException {
        List<String> configTypes = new ArrayList<>();
        if ("jar".equals(baseUri.getScheme())) {
            FileSystem fs = getOrCreateFileSystem(baseUri);
            Path base = fs.getPath(basePath);
            Files.walk(base, 1)
                    .filter(p -> Files.isDirectory(p) && !p.equals(base))
                    .forEach(p -> configTypes.add(p.getFileName().toString()));
        } else {
            Path base = Paths.get(baseUri);
            Files.walk(base, 1)
                    .filter(p -> Files.isDirectory(p) && !p.equals(base))
                    .forEach(p -> configTypes.add(p.getFileName().toString()));
        }
        return configTypes;
    }

    private void loadConfigsForClasspathType(String configType, String path) throws URISyntaxException, IOException {
        URI typeUri = JsonTransformer.class.getClassLoader().getResource(path).toURI();
        List<Path> configFiles;

        if ("jar".equals(typeUri.getScheme())) {
            FileSystem fs = getOrCreateFileSystem(typeUri);
            Path parentPath = fs.getPath(path);
            configFiles = Files.walk(parentPath, 1)
                    .filter(Files::isRegularFile)
                    .collect(Collectors.toList());
        } else {
            Path parentPath = Paths.get(typeUri);
            configFiles = Files.walk(parentPath, 1)
                    .filter(Files::isRegularFile)
                    .collect(Collectors.toList());
        }

        List<JsonTransformerConfig> tempConfigs = new ArrayList<>();
        for (Path configPath : configFiles) {
            String configFileName = configPath.getFileName().toString();
            log.debug("Loading config file: {}/{}", configType, configFileName);
            InputStream configStream = JsonTransformer.class.getClassLoader().getResourceAsStream(path + configFileName);
            if (configStream == null) {
                throw new RuntimeException("Config file not found on classpath: " + path + configFileName);
            }
            JsonTransformerConfig config = mapper.readValue(configStream, JsonTransformerConfig.class);
            tempConfigs.add(config);
        }

        log.info("Loaded {} config file(s) for configType='{}'", tempConfigs.size(), configType);
        this.configsMap.put(configType, tempConfigs);
    }

    private FileSystem getOrCreateFileSystem(URI uri) throws IOException {
        try {
            return FileSystems.getFileSystem(uri);
        } catch (FileSystemNotFoundException e) {
            return FileSystems.newFileSystem(uri, Collections.emptyMap());
        }
    }

    // ── File-system loading ──────────────────────────────────────────────────

    private void loadJsonSchemasFromFileSystem(Path configDirectory) throws IOException {
        if (!Files.isDirectory(configDirectory)) {
            throw new IllegalArgumentException(
                    "Config directory does not exist or is not a directory: " + configDirectory);
        }

        try (Stream<Path> subdirs = Files.walk(configDirectory, 1)) {
            List<Path> configTypeDirs = subdirs
                    .filter(p -> Files.isDirectory(p) && !p.equals(configDirectory))
                    .collect(Collectors.toList());

            if (configTypeDirs.isEmpty()) {
                log.warn("No config subdirectories found under '{}'", configDirectory);
            }

            for (Path subdir : configTypeDirs) {
                String configType = subdir.getFileName().toString();
                loadConfigsFromFileSystemDir(configType, subdir);
            }
        }
    }

    private void loadConfigsFromFileSystemDir(String configType, Path directory) throws IOException {
        List<JsonTransformerConfig> configs = new ArrayList<>();
        try (Stream<Path> files = Files.walk(directory, 1)) {
            List<Path> jsonFiles = files
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".json"))
                    .collect(Collectors.toList());

            for (Path file : jsonFiles) {
                log.debug("Loading config file: {}/{}", configType, file.getFileName());
                JsonTransformerConfig config = mapper.readValue(file.toFile(), JsonTransformerConfig.class);
                configs.add(config);
            }
        }
        log.info("Loaded {} config file(s) for configType='{}'", configs.size(), configType);
        this.configsMap.put(configType, configs);
    }

    // ── Transformation caching ───────────────────────────────────────────────

    private void cacheTransformations() {
        for (List<JsonTransformerConfig> configs : this.configsMap.values()) {
            for (JsonTransformerConfig config : configs) {
                if (config.getParserConfigs() == null) continue;
                for (var parserConfig : config.getParserConfigs()) {
                    if (parserConfig == null || parserConfig.getTargetSchema() == null
                            || parserConfig.getTargetSchema().getMappings() == null) continue;
                    for (SchemaMapping mapping : parserConfig.getTargetSchema().getMappings()) {
                        if (mapping == null) continue;
                        if (mapping.getTransformationClass() != null) {
                            cacheTransformationClass(mapping.getTransformationClass());
                        }
                        cacheFallbackClasses(mapping);
                    }
                }
            }
        }
    }

    private void cacheFallbackClasses(SchemaMapping mapping) {
        if (mapping.getFallbacks() == null) return;
        for (FallbackConfig fallback : mapping.getFallbacks()) {
            if (fallback.getTransformationClass() != null) {
                cacheTransformationClass(fallback.getTransformationClass());
            }
        }
    }

    private void cacheTransformationClass(String className) {
        if (className == null || transformationCache.containsKey(className)) return;
        try {
            Class<?> clazz = Class.forName(className);
            Transformation instance = (Transformation) clazz.getDeclaredConstructor().newInstance();
            transformationCache.put(className, instance);
            log.debug("Cached transformer: {}", className);
        } catch (Exception e) {
            log.error("Could not instantiate transformation class '{}'", className, e);
            throw new RuntimeException("Could not instantiate transformation class: " + className, e);
        }
    }
}
