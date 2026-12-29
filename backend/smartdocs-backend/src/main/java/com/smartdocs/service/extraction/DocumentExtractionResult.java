package com.smartdocs.service.extraction;

import com.smartdocs.entity.ExtractionSource;

public record DocumentExtractionResult(
        boolean textAvailable,
        String text,
        ExtractionSource source,
        String note
) {
}
