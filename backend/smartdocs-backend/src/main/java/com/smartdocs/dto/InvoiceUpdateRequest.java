package com.smartdocs.dto;

import com.smartdocs.entity.InvoiceReviewStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record InvoiceUpdateRequest(
        @Size(max = 255, message = "Vendor name must be at most 255 characters")
        String vendorName,

        @Size(max = 100, message = "Invoice number must be at most 100 characters")
        String invoiceNumber,

        LocalDate invoiceDate,
        LocalDate dueDate,

        @Size(max = 10, message = "Currency must be at most 10 characters")
        String currency,

        @Digits(integer = 15, fraction = 4, message = "Subtotal must have at most 15 integer digits and 4 decimal places")
        BigDecimal subtotal,

        @Digits(integer = 15, fraction = 4, message = "Tax amount must have at most 15 integer digits and 4 decimal places")
        BigDecimal taxAmount,

        @Digits(integer = 15, fraction = 4, message = "Total amount must have at most 15 integer digits and 4 decimal places")
        BigDecimal totalAmount,

        InvoiceReviewStatus reviewStatus,

        @Size(max = 2000, message = "Reviewer notes must be at most 2000 characters")
        String reviewerNotes,

        @Valid
        List<InvoiceLineItemRequest> lineItems
) {
}
