package com.smartdocs.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record InvoiceLineItemRequest(
        @Size(max = 1000, message = "Line item description must be at most 1000 characters")
        String description,

        @Digits(integer = 15, fraction = 4, message = "Quantity must have at most 15 integer digits and 4 decimal places")
        BigDecimal quantity,

        @Digits(integer = 15, fraction = 4, message = "Unit price must have at most 15 integer digits and 4 decimal places")
        BigDecimal unitPrice,

        @Digits(integer = 15, fraction = 4, message = "Line total must have at most 15 integer digits and 4 decimal places")
        BigDecimal lineTotal
) {
}
