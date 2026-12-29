package com.smartdocs.service.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withTooManyRequests;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartdocs.config.GeminiProperties;
import java.net.SocketTimeoutException;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GeminiInvoiceAiExtractorTest {

    private static final String TEST_API_KEY = "test-gemini-key-not-real";
    private static final String DEFAULT_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent";

    private GeminiProperties properties;
    private ObjectMapper objectMapper;
    private MockRestServiceServer mockServer;
    private GeminiInvoiceAiExtractor extractor;

    @BeforeEach
    void setUp() {
        properties = new GeminiProperties();
        properties.setApiKey(TEST_API_KEY);
        properties.setModel(GeminiProperties.DEFAULT_MODEL);
        properties.setBaseUrl(GeminiProperties.DEFAULT_BASE_URL);
        properties.setTimeoutSeconds(15);

        objectMapper = new ObjectMapper();
        RestClient.Builder builder = RestClient.builder().baseUrl(GeminiProperties.DEFAULT_BASE_URL);
        mockServer = MockRestServiceServer.bindTo(builder).build();
        extractor = new GeminiInvoiceAiExtractor(properties, objectMapper, builder.build());
    }

    @Test
    void extractsStructuredInvoiceJsonAndPreservesNullForMissingValues() {
        String geminiResponse = """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          {
                            "text": "{\\"vendorName\\":\\"Acme Supplies Inc.\\",\\"invoiceNumber\\":\\"INV-2026-042\\",\\"invoiceDate\\":\\"2026-12-10\\",\\"dueDate\\":null,\\"currency\\":\\"USD\\",\\"subtotal\\":100.00,\\"taxAmount\\":null,\\"totalAmount\\":100.00,\\"lineItems\\":[{\\"description\\":\\"Paper Box\\",\\"quantity\\":4,\\"unitPrice\\":25.00,\\"lineTotal\\":100.00}]}"
                          }
                        ]
                      },
                      "finishReason": "STOP"
                    }
                  ]
                }
                """;

        mockServer.expect(once(), requestTo(DEFAULT_ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", TEST_API_KEY))
                .andExpect(headerDoesNotExist("Authorization"))
                .andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
                .andExpect(jsonPath("$.generationConfig.temperature").value(0))
                .andExpect(jsonPath("$.systemInstruction.parts[0].text").exists())
                .andExpect(jsonPath("$.contents[0].parts[0].text").exists())
                .andRespond(withSuccess(geminiResponse, MediaType.APPLICATION_JSON));

        AiExtractionResult result = extractor.extract("Invoice INV-2026-042 Acme Supplies Inc.", "invoice.pdf");

        mockServer.verify();
        assertThat(result.available()).isTrue();
        assertThat(result.note()).isNull();
        assertThat(result.data().vendorName()).isEqualTo("Acme Supplies Inc.");
        assertThat(result.data().invoiceNumber()).isEqualTo("INV-2026-042");
        assertThat(result.data().invoiceDate()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(result.data().dueDate()).isNull();
        assertThat(result.data().currency()).isEqualTo("USD");
        assertThat(result.data().subtotal()).isEqualByComparingTo("100.00");
        assertThat(result.data().taxAmount()).isNull();
        assertThat(result.data().totalAmount()).isEqualByComparingTo("100.00");
        assertThat(result.data().lineItems()).hasSize(1);
        assertThat(result.data().lineItems().get(0).description()).isEqualTo("Paper Box");
    }

    @Test
    void usesConfiguredModelInGenerateContentUrl() {
        properties.setModel("gemini-2.5-flash");
        String customEndpoint =
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent";
        String geminiResponse = """
                {
                  "candidates": [
                    { "content": { "parts": [ { "text": "{\\"vendorName\\":\\"Beta LLC\\",\\"lineItems\\":[]}" } ] } }
                  ]
                }
                """;

        mockServer.expect(once(), requestTo(customEndpoint))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", TEST_API_KEY))
                .andRespond(withSuccess(geminiResponse, MediaType.APPLICATION_JSON));

        AiExtractionResult result = extractor.extract("Beta LLC invoice text", "beta.pdf");

        mockServer.verify();
        assertThat(result.available()).isTrue();
        assertThat(result.data().vendorName()).isEqualTo("Beta LLC");
        assertThat(result.data().invoiceNumber()).isNull();
    }

    @Test
    void missingApiKeyReturnsUnavailableWithoutMakingHttpCall() {
        properties.setApiKey("   ");

        assertThat(extractor.isConfigured()).isFalse();
        AiExtractionResult result = extractor.extract("Invoice text", "invoice.pdf");

        mockServer.verify();
        assertThat(result.available()).isFalse();
        assertThat(result.note()).contains("GEMINI_API_KEY is missing");
    }

    @Test
    void rateLimit429DoesNotRetryAndReturnsClearMessage() {
        mockServer.expect(once(), requestTo(DEFAULT_ENDPOINT))
                .andRespond(withTooManyRequests());

        AiExtractionResult result = extractor.extract("Invoice text", "invoice.pdf");

        mockServer.verify();
        assertThat(result.available()).isFalse();
        assertThat(result.note()).contains("429").contains("No automatic retry");
        assertThat(result.note()).doesNotContain(TEST_API_KEY);
    }

    @Test
    void authenticationFailureReturnsClearMessageWithoutExposingKey() {
        mockServer.expect(once(), requestTo(DEFAULT_ENDPOINT))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        AiExtractionResult result = extractor.extract("Invoice text", "invoice.pdf");

        mockServer.verify();
        assertThat(result.available()).isFalse();
        assertThat(result.note()).contains("401").contains("GEMINI_API_KEY");
        assertThat(result.note()).doesNotContain(TEST_API_KEY);
    }

    @Test
    void unavailableModel404ReturnsClearMessage() {
        mockServer.expect(once(), requestTo(DEFAULT_ENDPOINT))
                .andRespond(withResourceNotFound());

        AiExtractionResult result = extractor.extract("Invoice text", "invoice.pdf");

        mockServer.verify();
        assertThat(result.available()).isFalse();
        assertThat(result.note()).contains("404").contains("gemini-3.5-flash-lite");
    }

    @Test
    void timeoutReturnsGracefulMessageWithNoRetry() {
        mockServer.expect(once(), requestTo(DEFAULT_ENDPOINT))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        AiExtractionResult result = extractor.extract("Invoice text", "invoice.pdf");

        mockServer.verify();
        assertThat(result.available()).isFalse();
        assertThat(result.note()).contains("timed out").contains("No automatic retry");
    }

    @Test
    void malformedJsonInModelOutputReturnsUnavailable() {
        String badInnerJson = """
                {
                  "candidates": [
                    { "content": { "parts": [ { "text": "{not valid json" } ] } }
                  ]
                }
                """;
        mockServer.expect(once(), requestTo(DEFAULT_ENDPOINT))
                .andRespond(withSuccess(badInnerJson, MediaType.APPLICATION_JSON));

        AiExtractionResult result = extractor.extract("Invoice text", "invoice.pdf");

        mockServer.verify();
        assertThat(result.available()).isFalse();
        assertThat(result.note()).contains("invalid JSON");
    }

    @Test
    void emptyCandidatesWithBlockReasonReturnsClearMessage() {
        String blockedResponse = """
                {
                  "candidates": [],
                  "promptFeedback": { "blockReason": "SAFETY" }
                }
                """;
        mockServer.expect(once(), requestTo(DEFAULT_ENDPOINT))
                .andRespond(withSuccess(blockedResponse, MediaType.APPLICATION_JSON));

        AiExtractionResult result = extractor.extract("Invoice text", "invoice.pdf");

        mockServer.verify();
        assertThat(result.available()).isFalse();
        assertThat(result.note()).contains("SAFETY");
    }
}
