package com.smartdocs.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Native Google Gemini Developer API configuration.
 * API key must be supplied via {@code GEMINI_API_KEY} environment variable only.
 */
@ConfigurationProperties(prefix = "app.ai.gemini")
public class GeminiProperties {

    public static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
    public static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";

    private String apiKey = "";
    private String model = DEFAULT_MODEL;
    private String baseUrl = DEFAULT_BASE_URL;
    private int timeoutSeconds = 30;

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }
}
