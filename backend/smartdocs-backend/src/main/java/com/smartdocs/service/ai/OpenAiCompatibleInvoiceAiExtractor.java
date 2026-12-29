package com.smartdocs.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartdocs.config.AiProperties;
import com.smartdocs.dto.ExtractedInvoiceData;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Calls any OpenAI-compatible {@code /chat/completions} API using environment-configured
 * credentials. Never fabricates missing values: the prompt enforces returning {@code null}
 * for any missing or uncertain field.
 */
@Service
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "openai-compatible")
public class OpenAiCompatibleInvoiceAiExtractor implements InvoiceAiExtractor {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleInvoiceAiExtractor.class);

    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OpenAiCompatibleInvoiceAiExtractor(
            AiProperties properties,
            ObjectMapper objectMapper,
            RestClient.Builder restClientBuilder
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofSeconds(Math.max(5, properties.getTimeoutSeconds()));
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);

        String baseUrl = properties.getBaseUrl() == null
                ? "https://api.openai.com/v1"
                : properties.getBaseUrl().replaceAll("/+$", "");

        this.restClient = restClientBuilder
                .requestFactory(requestFactory)
                .baseUrl(baseUrl)
                .build();
    }

    @Override
    public boolean isConfigured() {
        return properties.getApiKey() != null && !properties.getApiKey().isBlank();
    }

    @Override
    public String getProviderName() {
        return "openai-compatible";
    }

    @Override
    public AiExtractionResult extract(String documentText, String filename) {
        if (!isConfigured()) {
            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "AI_PROVIDER is set to openai-compatible, but AI_API_KEY is missing. "
                            + "Provide AI_API_KEY in the backend environment to enable extraction."
            );
        }

        if (documentText == null || documentText.isBlank()) {
            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "No document text was available to send to the AI extraction provider."
            );
        }

        Map<String, Object> payload = Map.of(
                "model", properties.getModel(),
                "temperature", 0,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", InvoiceExtractionJsonParser.SYSTEM_PROMPT),
                        Map.of(
                                "role", "user",
                                "content", "Filename: " + filename + "\n\nDocument Text:\n" + documentText
                        )
                )
        );

        try {
            String rawResponse = restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBearerAuth(properties.getApiKey()))
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            if (rawResponse == null || rawResponse.isBlank()) {
                return new AiExtractionResult(
                        false,
                        ExtractedInvoiceData.empty(),
                        "AI extraction provider returned an empty response."
                );
            }

            JsonNode root = objectMapper.readTree(rawResponse);
            JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
            if (!contentNode.isTextual() || contentNode.asText().isBlank()) {
                return new AiExtractionResult(
                        false,
                        ExtractedInvoiceData.empty(),
                        "AI extraction provider response did not contain message content."
                );
            }

            ExtractedInvoiceData data = parseExtractedJson(contentNode.asText());
            return new AiExtractionResult(true, data, null);
        } catch (Exception ex) {
            log.warn("AI extraction call failed for provider '{}' and model '{}': {}",
                    getProviderName(), properties.getModel(), ex.getMessage());
            return new AiExtractionResult(
                    false,
                    ExtractedInvoiceData.empty(),
                    "AI extraction failed. The document has been saved for manual review."
            );
        }
    }

    ExtractedInvoiceData parseExtractedJson(String rawContent) throws Exception {
        return InvoiceExtractionJsonParser.parse(objectMapper, rawContent);
    }
}
