package com.intuit.json2jsontransformer.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * Top-level config object representing one JSON configuration file.
 * A single file contains a list of {@link ParserConfig} entries, one per output field.
 */
@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class JsonTransformerConfig implements Serializable {

    /** The ordered list of field extraction rules. */
    @JsonProperty("parser_configs")
    private List<ParserConfig> parserConfigs;
}
