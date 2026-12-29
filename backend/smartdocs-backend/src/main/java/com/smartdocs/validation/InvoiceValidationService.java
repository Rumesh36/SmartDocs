package com.smartdocs.validation;

import com.smartdocs.dto.ValidationSeverity;
import com.smartdocs.dto.ValidationWarningDto;
import com.smartdocs.entity.Invoice;
import com.smartdocs.entity.InvoiceLineItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Deterministic arithmetic and completeness checks for extracted or edited invoices.
 *
 * <p>All currency comparisons round using {@link RoundingMode#HALF_UP} to 2 decimal places.
 * Warnings are advisory: the human reviewer remains the final decision-maker.
 */
@Service
public class InvoiceValidationService {

    private static final int CURRENCY_SCALE = 2;

    public List<ValidationWarningDto> validate(Invoice invoice) {
        List<ValidationWarningDto> warnings = new ArrayList<>();

        validateRequiredFields(invoice, warnings);
        validateDateRange(invoice, warnings);
        validateLineItems(invoice.getLineItems(), warnings);
        validateSubtotalAgainstLineItems(invoice.getLineItems(), invoice.getSubtotal(), warnings);
        validateTotalAgainstSubtotalAndTax(invoice.getSubtotal(), invoice.getTaxAmount(), invoice.getTotalAmount(), warnings);

        return warnings;
    }

    private void validateRequiredFields(Invoice invoice, List<ValidationWarningDto> warnings) {
        if (isBlank(invoice.getVendorName())) {
            warnings.add(new ValidationWarningDto(
                    "MISSING_VENDOR_NAME",
                    ValidationSeverity.ERROR,
                    "vendorName",
                    "Vendor name is required.",
                    null,
                    null
            ));
        }

        if (isBlank(invoice.getInvoiceNumber())) {
            warnings.add(new ValidationWarningDto(
                    "MISSING_INVOICE_NUMBER",
                    ValidationSeverity.ERROR,
                    "invoiceNumber",
                    "Invoice number is required.",
                    null,
                    null
            ));
        }

        if (invoice.getInvoiceDate() == null) {
            warnings.add(new ValidationWarningDto(
                    "MISSING_INVOICE_DATE",
                    ValidationSeverity.ERROR,
                    "invoiceDate",
                    "Invoice date is required.",
                    null,
                    null
            ));
        }

        if (invoice.getTotalAmount() == null) {
            warnings.add(new ValidationWarningDto(
                    "MISSING_TOTAL_AMOUNT",
                    ValidationSeverity.ERROR,
                    "totalAmount",
                    "Total amount is required.",
                    null,
                    null
            ));
        }
    }

    private void validateDateRange(Invoice invoice, List<ValidationWarningDto> warnings) {
        if (invoice.getInvoiceDate() != null
                && invoice.getDueDate() != null
                && invoice.getDueDate().isBefore(invoice.getInvoiceDate())) {
            warnings.add(new ValidationWarningDto(
                    "INVALID_DATE_RANGE",
                    ValidationSeverity.WARNING,
                    "dueDate",
                    "Due date (" + invoice.getDueDate() + ") is earlier than invoice date ("
                            + invoice.getInvoiceDate() + ").",
                    null,
                    null
            ));
        }
    }

    private void validateLineItems(List<InvoiceLineItem> lineItems, List<ValidationWarningDto> warnings) {
        if (lineItems == null || lineItems.isEmpty()) {
            return;
        }

        for (int i = 0; i < lineItems.size(); i++) {
            InvoiceLineItem item = lineItems.get(i);
            String field = "lineItems[" + i + "].lineTotal";

            if (item.getQuantity() == null || item.getUnitPrice() == null) {
                continue;
            }

            BigDecimal expectedLineTotal = roundCurrency(item.getQuantity().multiply(item.getUnitPrice()));
            if (item.getLineTotal() == null) {
                warnings.add(new ValidationWarningDto(
                        "MISSING_LINE_TOTAL",
                        ValidationSeverity.WARNING,
                        field,
                        "Line item " + (i + 1) + " is missing line total (expected " + expectedLineTotal
                                + " from quantity × unit price).",
                        expectedLineTotal,
                        null
                ));
                continue;
            }

            BigDecimal actualLineTotal = roundCurrency(item.getLineTotal());
            if (expectedLineTotal.compareTo(actualLineTotal) != 0) {
                warnings.add(new ValidationWarningDto(
                        "LINE_ITEM_CALCULATION_MISMATCH",
                        ValidationSeverity.ERROR,
                        field,
                        "Line item " + (i + 1) + " total mismatch: quantity × unit price equals "
                                + expectedLineTotal + ", but line total is " + actualLineTotal + ".",
                        expectedLineTotal,
                        actualLineTotal
                ));
            }
        }
    }

    private void validateSubtotalAgainstLineItems(
            List<InvoiceLineItem> lineItems,
            BigDecimal subtotal,
            List<ValidationWarningDto> warnings
    ) {
        if (lineItems == null || lineItems.isEmpty() || subtotal == null) {
            return;
        }

        BigDecimal sum = BigDecimal.ZERO;
        boolean hasMissingLineTotal = false;

        for (InvoiceLineItem item : lineItems) {
            if (item.getLineTotal() == null) {
                hasMissingLineTotal = true;
            } else {
                sum = sum.add(item.getLineTotal());
            }
        }

        if (hasMissingLineTotal) {
            warnings.add(new ValidationWarningDto(
                    "INCOMPLETE_LINE_TOTALS",
                    ValidationSeverity.WARNING,
                    "subtotal",
                    "Subtotal cannot be fully reconciled because one or more line items are missing a line total.",
                    null,
                    roundCurrency(subtotal)
            ));
            return;
        }

        BigDecimal expectedSubtotal = roundCurrency(sum);
        BigDecimal actualSubtotal = roundCurrency(subtotal);
        if (expectedSubtotal.compareTo(actualSubtotal) != 0) {
            warnings.add(new ValidationWarningDto(
                    "SUBTOTAL_MISMATCH",
                    ValidationSeverity.ERROR,
                    "subtotal",
                    "Sum of line items (" + expectedSubtotal + ") does not match subtotal ("
                            + actualSubtotal + ").",
                    expectedSubtotal,
                    actualSubtotal
            ));
        }
    }

    private void validateTotalAgainstSubtotalAndTax(
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            List<ValidationWarningDto> warnings
    ) {
        if (subtotal == null || totalAmount == null) {
            return;
        }

        BigDecimal effectiveTax = taxAmount == null ? BigDecimal.ZERO : taxAmount;
        BigDecimal expectedTotal = roundCurrency(subtotal.add(effectiveTax));
        BigDecimal actualTotal = roundCurrency(totalAmount);

        if (expectedTotal.compareTo(actualTotal) != 0) {
            String taxNote = taxAmount == null ? " (tax amount was not provided and treated as 0.00)" : "";
            warnings.add(new ValidationWarningDto(
                    "TOTAL_MISMATCH",
                    ValidationSeverity.ERROR,
                    "totalAmount",
                    "Subtotal + tax (" + expectedTotal + ") does not match total amount ("
                            + actualTotal + ")" + taxNote + ".",
                    expectedTotal,
                    actualTotal
            ));
        }
    }

    private BigDecimal roundCurrency(BigDecimal value) {
        return value.setScale(CURRENCY_SCALE, RoundingMode.HALF_UP);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
