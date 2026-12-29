package com.smartdocs.service.ai;

import com.smartdocs.dto.ExtractedInvoiceData;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "none", matchIfMissing = true)
public class UnconfiguredInvoiceAiExtractor implements InvoiceAiExtractor {

    @Override
    public boolean isConfigured() {
        return false;
    }

    @Override
    public String getProviderName() {
        return "none";
    }

    @Override
    public AiExtractionResult extract(String documentText, String filename) {
        return new AiExtractionResult(
                false,
                ExtractedInvoiceData.empty(),
                "AI extraction provider is not configured (AI_PROVIDER=none). "
                        + "Set AI_PROVIDER=gemini with GEMINI_API_KEY (or AI_PROVIDER=openai-compatible with AI_API_KEY) "
                        + "to enable automated field extraction, or enter invoice details manually for review."
        );
    }
}
