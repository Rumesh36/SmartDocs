
package com.smartdocs.service.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartdocs.config.GeminiProperties;
import com.smartdocs.dto.ExtractedInvoiceData;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Service
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "gemini")
public class GeminiInvoiceAiExtractor implements InvoiceAiExtractor {

    private static final Logger log =
            LoggerFactory.getLogger(GeminiInvoiceAiExtractor.class);

    private static final String API_KEY_HEADER = "x-goog-api-key";

    private final GeminiProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    @Autowired
    public GeminiInvoiceAiExtractor(
            GeminiProperties properties,
            ObjectMapper objectMapper,
            RestClient.Builder restClientBuilder
    ) {
        this(properties, objectMapper, buildRestClient(properties, restClientBuilder));
    }

    GeminiInvoiceAiExtractor(
            GeminiProperties properties,
            ObjectMapper objectMapper,
            RestClient restClient
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
    }

    private static RestClient buildRestClient(
            GeminiProperties properties,
            RestClient.Builder restClientBuilder
    ) {
        SimpleClientHttpRequestFactory requestFactory =
                new SimpleClientHttpRequestFactory();

        Duration timeout =
                Duration.ofSeconds(Math.max(5, properties.getTimeoutSeconds()));

        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);

        String baseUrl = normalizeBaseUrl(properties.getBaseUrl());

        return restClientBuilder
                .requestFactory(requestFactory)
                .baseUrl(baseUrl)
                .build();
    }

    static String normalizeBaseUrl(String rawBaseUrl) {
        String base = rawBaseUrl == null || rawBaseUrl.isBlank()
                ? GeminiProperties.DEFAULT_BASE_URL
                : rawBaseUrl.trim();

        return base.replaceAll("/+$", "");
    }

    @Override
    public boolean isConfigured() {
        return properties.getApiKey() != null
                && !properties.getApiKey().isBlank();
    }

    @Override
    public String getProviderName() {
        return "gemini";
    }

    @Override
    public AiExtractionResult extract(String documentText, String filename) {

        if (!isConfigured()) {
            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "AI_PROVIDER is set to gemini, but GEMINI_API_KEY is missing. "
                            + "Set GEMINI_API_KEY in the backend environment."
            );
        }

        String model = properties.getModel() == null
                ? ""
                : properties.getModel().trim();

        if (model.isEmpty()) {
            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "GEMINI_MODEL is blank. Set GEMINI_MODEL (default: "
                            + GeminiProperties.DEFAULT_MODEL + ")."
            );
        }

        if (documentText == null || documentText.isBlank()) {
            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "No document text was available to send to Gemini."
            );
        }

        Map<String, Object> payload =
                buildGenerateContentPayload(documentText, filename);

        try {
            String rawResponse = restClient.post()
                    .uri("/models/{model}:generateContent", model)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(API_KEY_HEADER, properties.getApiKey().trim())
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            return parseGenerateContentResponse(rawResponse);

        } catch (RestClientResponseException ex) {
            return handleHttpError(ex, model);

        } catch (ResourceAccessException ex) {

            boolean isTimeout =
                    ex.getCause() instanceof SocketTimeoutException
                    || (ex.getMessage() != null
                    && ex.getMessage().toLowerCase().contains("timed out"));

            if (isTimeout) {
                log.warn(
                        "Gemini API request timed out for model '{}' after {}s",
                        model,
                        properties.getTimeoutSeconds()
                );

                return new AiExtractionResult(
                        false,
                        ExtractedInvoiceData.empty(),
                        "Gemini API request timed out after "
                                + properties.getTimeoutSeconds()
                                + " seconds. No automatic retry was performed."
                );
            }

            log.warn(
                    "Gemini API network error for model '{}': {}",
                    model,
                    ex.getMessage()
            );

            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "Unable to reach the Gemini API. "
                            + "No automatic retry was performed; saved for manual review."
            );

        } catch (Exception ex) {

            log.warn(
                    "Unexpected error during Gemini extraction for model '{}': {}",
                    model,
                    ex.getClass().getSimpleName()
            );

            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "Gemini extraction failed unexpectedly. "
                            + "The document has been saved for manual review."
            );
        }
    }

    /**
     * Handles Gemini HTTP errors and extracts Google's actual error message.
     */
    private AiExtractionResult handleHttpError(
            RestClientResponseException ex,
            String model
    ) {
        int statusCode = ex.getStatusCode().value();

        String apiMessage =
                "No additional error details provided by Google.";

        try {
            String responseBody = ex.getResponseBodyAsString();

            if (responseBody != null && !responseBody.isBlank()) {
                JsonNode errorJson = objectMapper.readTree(responseBody);

                String message = errorJson
                        .path("error")
                        .path("message")
                        .asText("");

                if (!message.isBlank()) {
                    apiMessage = message.length() > 500
                            ? message.substring(0, 500)
                            : message;
                }
            }
        } catch (Exception ignored) {
            // Keep the safe fallback message.
        }

        log.warn(
                "Gemini API HTTP {} for model '{}': {}",
                statusCode,
                model,
                apiMessage
        );

        String note = "Gemini API request failed (HTTP "
                + statusCode
                + "): "
                + apiMessage;

        if (statusCode == 401 || statusCode == 403) {
            note += " Check GEMINI_API_KEY and its permissions.";
        }

        if (statusCode == 404) {
            note += " Check whether the configured Gemini model '"
                    + model
                    + "' is available for your API key.";
        }

        note += " No automatic retry was performed; saved for manual review.";

        return new AiExtractionResult(
                false,
                ExtractedInvoiceData.empty(),
                note
        );
    }

    private AiExtractionResult parseGenerateContentResponse(
            String rawResponse
    ) {

        if (rawResponse == null || rawResponse.isBlank()) {
            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "Gemini API returned an empty response."
            );
        }

        JsonNode root;

        try {
            root = objectMapper.readTree(rawResponse);

        } catch (JsonProcessingException ex) {
            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "Gemini API returned malformed JSON response. "
                            + "Saved for manual review."
            );
        }

        JsonNode candidates = root.path("candidates");

        if (!candidates.isArray() || candidates.isEmpty()) {

            String blockReason = root
                    .path("promptFeedback")
                    .path("blockReason")
                    .asText("");

            String note = blockReason.isBlank()
                    ? "Gemini API returned no extraction candidates. "
                            + "Saved for manual review."
                    : "Gemini API blocked or skipped extraction ("
                            + blockReason + "). Saved for manual review.";

            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    note
            );
        }

        JsonNode parts = candidates.get(0)
                .path("content")
                .path("parts");

        String modelText = extractFirstTextPart(parts);

        if (modelText == null || modelText.isBlank()) {
            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "Gemini API response did not contain text content. "
                            + "Saved for manual review."
            );
        }

        try {
            ExtractedInvoiceData data =
                    InvoiceExtractionJsonParser.parse(objectMapper, modelText);

            return new AiExtractionResult(true, data, null);

        } catch (JsonProcessingException | IllegalArgumentException ex) {

            log.warn(
                    "Gemini API returned invalid invoice JSON: {}",
                    ex.getMessage()
            );

            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "Gemini API returned invalid JSON for invoice fields. "
                            + "Saved for manual review."
            );
        }
    }

    private String extractFirstTextPart(JsonNode parts) {

        if (!parts.isArray()) {
            return null;
        }

        for (JsonNode part : parts) {
            if (part.has("text") && part.get("text").isTextual()) {
                return part.get("text").asText();
            }
        }

        return null;
    }

    private Map<String, Object> buildGenerateContentPayload(
            String documentText,
            String filename
    ) {

        String userPrompt =
                "Filename: " + (filename == null ? "unknown" : filename)
                + "\n\nDocument Text:\n" + documentText;

        Map<String, Object> generationConfig = new LinkedHashMap<>();

        generationConfig.put("temperature", 0);
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("responseSchema", buildResponseSchema());

        return Map.of(
                "systemInstruction",
                Map.of(
                        "parts",
                        List.of(
                                Map.of(
                                        "text",
                                        InvoiceExtractionJsonParser.SYSTEM_PROMPT
                                )
                        )
                ),

                "contents",
                List.of(
                        Map.of(
                                "role",
                                "user",
                                "parts",
                                List.of(
                                        Map.of("text", userPrompt)
                                )
                        )
                ),

                "generationConfig",
                generationConfig
        );
    }

    private Map<String, Object> buildResponseSchema() {

        Map<String, Object> lineItemProperties =
                new LinkedHashMap<>();

        lineItemProperties.put(
                "description",
                nullableSchema("STRING")
        );

        lineItemProperties.put(
                "quantity",
                nullableSchema("NUMBER")
        );

        lineItemProperties.put(
                "unitPrice",
                nullableSchema("NUMBER")
        );

        lineItemProperties.put(
                "lineTotal",
                nullableSchema("NUMBER")
        );

        Map<String, Object> properties =
                new LinkedHashMap<>();

        properties.put("vendorName", nullableSchema("STRING"));
        properties.put("invoiceNumber", nullableSchema("STRING"));
        properties.put("invoiceDate", nullableSchema("STRING"));
        properties.put("dueDate", nullableSchema("STRING"));
        properties.put("currency", nullableSchema("STRING"));
        properties.put("subtotal", nullableSchema("NUMBER"));
        properties.put("taxAmount", nullableSchema("NUMBER"));
        properties.put("totalAmount", nullableSchema("NUMBER"));

        properties.put(
                "lineItems",
                Map.of(
                        "type", "ARRAY",
                        "items",
                        Map.of(
                                "type", "OBJECT",
                                "properties", lineItemProperties
                        )
                )
        );

        return Map.of(
                "type",
                "OBJECT",

                "properties",
                properties,

                "required",
                List.of(
                        "vendorName",
                        "invoiceNumber",
                        "invoiceDate",
                        "dueDate",
                        "currency",
                        "subtotal",
                        "taxAmount",
                        "totalAmount",
                        "lineItems"
                )
        );
    }

    private Map<String, Object> nullableSchema(String type) {
        return Map.of(
                "type", type,
                "nullable", true
        );
    }
}
