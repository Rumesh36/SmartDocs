package com.smartdocs.service.extraction;

public record OcrResult(
        boolean available,
        String text,
        String note
) {
}
