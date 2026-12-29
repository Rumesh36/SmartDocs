package com.smartdocs.dto;

import com.smartdocs.entity.ExtractionStatus;
import com.smartdocs.entity.InvoiceReviewStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record InvoiceSummaryResponse(
        UUID id,
        String originalFilename,
        String contentType,
        ExtractionStatus extractionStatus,
        String vendorName,
        String invoiceNumber,
        LocalDate invoiceDate,
        LocalDate dueDate,
        String currency,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        InvoiceReviewStatus reviewStatus,
        boolean possibleDuplicate,
        int validationWarningCount,
        int duplicateWarningCount,
        Instant createdAt,
        Instant updatedAt
) {
}
