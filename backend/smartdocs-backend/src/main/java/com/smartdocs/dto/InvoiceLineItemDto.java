package com.smartdocs.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record InvoiceLineItemDto(
        UUID id,
        Integer lineOrder,
        String description,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal
) {
}
