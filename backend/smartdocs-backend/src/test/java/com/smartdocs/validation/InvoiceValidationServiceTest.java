package com.smartdocs.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.smartdocs.dto.ValidationSeverity;
import com.smartdocs.dto.ValidationWarningDto;
import com.smartdocs.entity.Invoice;
import com.smartdocs.entity.InvoiceLineItem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class InvoiceValidationServiceTest {

    private final InvoiceValidationService validationService = new InvoiceValidationService();

    @Test
    void validInvoiceProducesNoWarnings() {
        Invoice invoice = baseValidInvoice();

        List<ValidationWarningDto> warnings = validationService.validate(invoice);

        assertThat(warnings).isEmpty();
    }

    @Test
    void missingRequiredFieldsAreFlagged() {
        Invoice invoice = new Invoice();

        List<ValidationWarningDto> warnings = validationService.validate(invoice);

        assertThat(warnings)
                .extracting(ValidationWarningDto::code)
                .containsExactlyInAnyOrder(
                        "MISSING_VENDOR_NAME",
                        "MISSING_INVOICE_NUMBER",
                        "MISSING_INVOICE_DATE",
                        "MISSING_TOTAL_AMOUNT"
                );
    }

    @Test
    void subtotalPlusTaxMismatchWithTotalIsFlagged() {
        Invoice invoice = baseValidInvoice();
        invoice.setTotalAmount(new BigDecimal("125.00"));

        List<ValidationWarningDto> warnings = validationService.validate(invoice);

        assertThat(warnings).hasSize(1);
        ValidationWarningDto warning = warnings.get(0);
        assertThat(warning.code()).isEqualTo("TOTAL_MISMATCH");
        assertThat(warning.severity()).isEqualTo(ValidationSeverity.ERROR);
        assertThat(warning.expectedValue()).isEqualByComparingTo("110.00");
        assertThat(warning.actualValue()).isEqualByComparingTo("125.00");
    }

    @Test
    void nullTaxIsTreatedAsZeroForTotalCheck() {
        Invoice invoice = baseValidInvoice();
        invoice.setTaxAmount(null);
        invoice.setTotalAmount(new BigDecimal("100.00"));

        assertThat(validationService.validate(invoice)).isEmpty();

        invoice.setTotalAmount(new BigDecimal("108.00"));
        assertThat(validationService.validate(invoice))
                .extracting(ValidationWarningDto::code)
                .containsExactly("TOTAL_MISMATCH");
    }

    @Test
    void lineItemCalculationAndRoundingUseHalfUpScaleTwo() {
        Invoice invoice = baseValidInvoice();
        InvoiceLineItem roundedItem = lineItem("Widget", "3", "10.0033", "30.01");
        invoice.replaceLineItems(List.of(roundedItem));
        invoice.setSubtotal(new BigDecimal("30.01"));
        invoice.setTaxAmount(new BigDecimal("3.00"));
        invoice.setTotalAmount(new BigDecimal("33.01"));

        assertThat(validationService.validate(invoice)).isEmpty();

        roundedItem.setLineTotal(new BigDecimal("30.05"));
        List<ValidationWarningDto> warnings = validationService.validate(invoice);
        assertThat(warnings)
                .extracting(ValidationWarningDto::code)
                .containsExactlyInAnyOrder("LINE_ITEM_CALCULATION_MISMATCH", "SUBTOTAL_MISMATCH");
    }

    @Test
    void sumOfLineItemsMismatchWithSubtotalIsFlagged() {
        Invoice invoice = baseValidInvoice();
        invoice.setSubtotal(new BigDecimal("95.00"));
        invoice.setTotalAmount(new BigDecimal("105.00"));

        List<ValidationWarningDto> warnings = validationService.validate(invoice);

        assertThat(warnings).hasSize(1);
        assertThat(warnings.get(0).code()).isEqualTo("SUBTOTAL_MISMATCH");
        assertThat(warnings.get(0).expectedValue()).isEqualByComparingTo("100.00");
        assertThat(warnings.get(0).actualValue()).isEqualByComparingTo("95.00");
    }

    @Test
    void missingLineTotalProducesIncompleteTotalsWarningInsteadOfFalseMismatch() {
        Invoice invoice = baseValidInvoice();
        invoice.replaceLineItems(List.of(
                lineItem("Item A", "2", "20.00", "40.00"),
                lineItem("Item B", "3", "20.00", null)
        ));

        List<ValidationWarningDto> warnings = validationService.validate(invoice);

        assertThat(warnings)
                .extracting(ValidationWarningDto::code)
                .containsExactlyInAnyOrder("MISSING_LINE_TOTAL", "INCOMPLETE_LINE_TOTALS");
    }

    @Test
    void dueDateBeforeInvoiceDateProducesWarning() {
        Invoice invoice = baseValidInvoice();
        invoice.setInvoiceDate(LocalDate.of(2026, 12, 20));
        invoice.setDueDate(LocalDate.of(2026, 12, 10));

        List<ValidationWarningDto> warnings = validationService.validate(invoice);

        assertThat(warnings).hasSize(1);
        assertThat(warnings.get(0).code()).isEqualTo("INVALID_DATE_RANGE");
        assertThat(warnings.get(0).severity()).isEqualTo(ValidationSeverity.WARNING);
    }

    private Invoice baseValidInvoice() {
        Invoice invoice = new Invoice();
        invoice.setVendorName("Acme Supplies Inc.");
        invoice.setInvoiceNumber("INV-1001");
        invoice.setInvoiceDate(LocalDate.of(2026, 12, 1));
        invoice.setDueDate(LocalDate.of(2026, 12, 31));
        invoice.setCurrency("USD");
        invoice.setSubtotal(new BigDecimal("100.00"));
        invoice.setTaxAmount(new BigDecimal("10.00"));
        invoice.setTotalAmount(new BigDecimal("110.00"));
        invoice.replaceLineItems(List.of(
                lineItem("Service A", "2", "30.00", "60.00"),
                lineItem("Service B", "1", "40.00", "40.00")
        ));
        return invoice;
    }

    private InvoiceLineItem lineItem(String desc, String qty, String unitPrice, String total) {
        InvoiceLineItem item = new InvoiceLineItem();
        item.setDescription(desc);
        item.setQuantity(qty == null ? null : new BigDecimal(qty));
        item.setUnitPrice(unitPrice == null ? null : new BigDecimal(unitPrice));
        item.setLineTotal(total == null ? null : new BigDecimal(total));
        return item;
    }
}
