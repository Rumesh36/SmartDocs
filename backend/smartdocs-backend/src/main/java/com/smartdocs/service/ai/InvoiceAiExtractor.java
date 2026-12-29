package com.smartdocs.service.ai;

public interface InvoiceAiExtractor {

    boolean isConfigured();

    String getProviderName();

    AiExtractionResult extract(String documentText, String filename);
}
