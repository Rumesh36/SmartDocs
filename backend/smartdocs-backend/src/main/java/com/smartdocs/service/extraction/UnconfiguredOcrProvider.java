package com.smartdocs.service.extraction;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.ocr.provider", havingValue = "none", matchIfMissing = true)
public class UnconfiguredOcrProvider implements OcrProvider {

    @Override
    public boolean isConfigured() {
        return false;
    }

    @Override
    public String getProviderName() {
        return "none";
    }

    @Override
    public OcrResult extractText(byte[] content, String contentType, String filename) {
        return new OcrResult(
                false,
                null,
                "No OCR/vision provider is configured (app.ocr.provider=none). "
                        + "Connect a real OcrProvider implementation to extract text from images or scanned PDFs."
        );
    }
}
