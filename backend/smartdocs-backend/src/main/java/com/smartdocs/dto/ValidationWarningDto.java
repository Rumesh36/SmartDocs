package com.smartdocs.dto;

import java.math.BigDecimal;

public record ValidationWarningDto(
        String code,
        ValidationSeverity severity,
        String field,
        String message,
        BigDecimal expectedValue,
        BigDecimal actualValue
) {
}
