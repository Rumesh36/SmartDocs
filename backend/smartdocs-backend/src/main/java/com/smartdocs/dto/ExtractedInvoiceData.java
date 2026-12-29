package com.smartdocs.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ExtractedInvoiceData(
        String vendorName,
        String invoiceNumber,
        LocalDate invoiceDate,
        LocalDate dueDate,
        String currency,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        List<ExtractedLineItemData> lineItems
) {
    public static ExtractedInvoiceData empty() {
        return new ExtractedInvoiceData(null, null, null, null, null, null, null, null, List.of());
    }

    public record ExtractedLineItemData(
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal
    ) {
    }
}
