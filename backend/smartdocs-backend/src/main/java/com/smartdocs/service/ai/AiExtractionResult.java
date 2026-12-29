package com.smartdocs.service.ai;

import com.smartdocs.dto.ExtractedInvoiceData;

public record AiExtractionResult(
        boolean available,
        ExtractedInvoiceData data,
        String note
) {
}
