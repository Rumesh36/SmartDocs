package com.smartdocs.dto;

import com.smartdocs.entity.ExtractionSource;
import com.smartdocs.entity.ExtractionStatus;
import com.smartdocs.entity.InvoiceReviewStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record InvoiceResponse(
        UUID id,
        String originalFilename,
        String contentType,
        Long fileSizeBytes,
        ExtractionSource extractionSource,
        ExtractionStatus extractionStatus,
        String extractionNote,
        String vendorName,
        String invoiceNumber,
        LocalDate invoiceDate,
        LocalDate dueDate,
        String currency,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        String rawExtractedText,
        InvoiceReviewStatus reviewStatus,
        String reviewerNotes,
        List<InvoiceLineItemDto> lineItems,
        List<ValidationWarningDto> validationWarnings,
        boolean possibleDuplicate,
        List<DuplicateWarningDto> duplicateWarnings,
        Instant createdAt,
        Instant updatedAt
) {
}
