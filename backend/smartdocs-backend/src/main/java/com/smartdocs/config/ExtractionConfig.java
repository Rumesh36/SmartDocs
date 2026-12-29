package com.smartdocs.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({AiProperties.class, GeminiProperties.class, UploadProperties.class, OcrProperties.class})
public class ExtractionConfig {
}
