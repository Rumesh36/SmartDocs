package com.smartdocs.validation;

import com.smartdocs.dto.DuplicateWarningDto;
import com.smartdocs.entity.Invoice;
import com.smartdocs.repository.InvoiceRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Flags potential duplicate invoices using normalized vendor name + invoice number.
 * Never automatically rejects or approves an invoice.
 */
@Service
public class DuplicateDetectionService {

    private final InvoiceRepository invoiceRepository;

    public DuplicateDetectionService(InvoiceRepository invoiceRepository) {
        this.invoiceRepository = invoiceRepository;
    }

    public String normalizeVendorName(String vendorName) {
        if (vendorName == null || vendorName.isBlank()) {
            return null;
        }
        String normalized = vendorName
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
        return normalized.isEmpty() ? null : normalized;
    }

    public String normalizeInvoiceNumber(String invoiceNumber) {
        if (invoiceNumber == null || invoiceNumber.isBlank()) {
            return null;
        }
        String normalized = invoiceNumber
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "");
        return normalized.isEmpty() ? null : normalized;
    }

    public List<DuplicateWarningDto> findDuplicates(Invoice invoice) {
        String normVendor = invoice.getNormalizedVendorName();
        String normNumber = invoice.getNormalizedInvoiceNumber();

        if (normVendor == null || normNumber == null) {
            return List.of();
        }

        List<Invoice> matches = invoice.getId() == null
                ? invoiceRepository.findByNormalizedVendorNameAndNormalizedInvoiceNumber(normVendor, normNumber)
                : invoiceRepository.findByNormalizedVendorNameAndNormalizedInvoiceNumberAndIdNot(
                        normVendor,
                        normNumber,
                        invoice.getId()
                );

        return matches.stream()
                .map(match -> new DuplicateWarningDto(
                        match.getId(),
                        match.getVendorName(),
                        match.getInvoiceNumber(),
                        match.getInvoiceDate(),
                        match.getTotalAmount(),
                        match.getReviewStatus(),
                        match.getCreatedAt(),
                        "Possible duplicate of invoice "
                                + match.getInvoiceNumber()
                                + " from "
                                + match.getVendorName()
                                + " (ID: " + match.getId() + "). Reviewer decision required."
                ))
                .toList();
    }
}
