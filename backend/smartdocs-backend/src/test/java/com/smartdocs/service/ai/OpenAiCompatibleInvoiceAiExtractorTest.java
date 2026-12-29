package com.smartdocs.service.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartdocs.config.AiProperties;
import com.smartdocs.dto.ExtractedInvoiceData;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class OpenAiCompatibleInvoiceAiExtractorTest {

    @Test
    void missingApiKeyReturnsUnavailableWithoutThrowing() {
        AiProperties properties = new AiProperties();
        properties.setProvider("openai-compatible");
        properties.setApiKey("");

        OpenAiCompatibleInvoiceAiExtractor extractor = new OpenAiCompatibleInvoiceAiExtractor(
                properties, new ObjectMapper(), RestClient.builder());

        assertThat(extractor.isConfigured()).isFalse();
        AiExtractionResult result = extractor.extract("Invoice text", "invoice.pdf");
        assertThat(result.available()).isFalse();
        assertThat(result.note()).contains("AI_API_KEY is missing");
    }

    @Test
    void parsesJsonWithCodeFencesAndPreservesNullForMissingOrInvalidFields() throws Exception {
        AiProperties properties = new AiProperties();
        properties.setProvider("openai-compatible");
        properties.setApiKey("test-key-not-used");

        OpenAiCompatibleInvoiceAiExtractor extractor = new OpenAiCompatibleInvoiceAiExtractor(
                properties, new ObjectMapper(), RestClient.builder());

        String modelOutput = """
                ```json
                {
                  "vendorName": "Acme Corp",
                  "invoiceNumber": "INV-99",
                  "invoiceDate": "2026-12-15",
                  "dueDate": "not-a-date",
                  "currency": null,
                  "subtotal": 100.50,
                  "taxAmount": "invalid",
                  "totalAmount": 100.50,
                  "lineItems": [
                    {
                      "description": "Consulting",
                      "quantity": 2,
                      "unitPrice": 50.25,
                      "lineTotal": 100.50
                    }
                  ]
                }
                ```
                """;

        ExtractedInvoiceData data = extractor.parseExtractedJson(modelOutput);

        assertThat(data.vendorName()).isEqualTo("Acme Corp");
        assertThat(data.invoiceNumber()).isEqualTo("INV-99");
        assertThat(data.invoiceDate()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(data.dueDate()).isNull();
        assertThat(data.currency()).isNull();
        assertThat(data.subtotal()).isEqualByComparingTo("100.50");
        assertThat(data.taxAmount()).isNull();
        assertThat(data.totalAmount()).isEqualByComparingTo("100.50");
        assertThat(data.lineItems()).hasSize(1);
        assertThat(data.lineItems().get(0).description()).isEqualTo("Consulting");
    }
}
