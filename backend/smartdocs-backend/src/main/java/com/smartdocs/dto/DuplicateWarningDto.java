package com.smartdocs.dto;

import com.smartdocs.entity.InvoiceReviewStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record DuplicateWarningDto(
        UUID matchingInvoiceId,
        String matchingVendorName,
        String matchingInvoiceNumber,
        LocalDate matchingInvoiceDate,
        BigDecimal matchingTotalAmount,
        InvoiceReviewStatus matchingReviewStatus,
        Instant matchingCreatedAt,
        String message
) {
}
