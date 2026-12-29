package com.smartdocs.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.smartdocs.dto.DuplicateWarningDto;
import com.smartdocs.entity.Invoice;
import com.smartdocs.entity.InvoiceReviewStatus;
import com.smartdocs.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DuplicateDetectionServiceTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @InjectMocks
    private DuplicateDetectionService duplicateDetectionService;

    @Test
    void normalizesVendorNameAndInvoiceNumberConsistently() {
        assertThat(duplicateDetectionService.normalizeVendorName("  Acme,   Inc. "))
                .isEqualTo("acme inc");
        assertThat(duplicateDetectionService.normalizeVendorName("ACME INC"))
                .isEqualTo("acme inc");
        assertThat(duplicateDetectionService.normalizeVendorName("   ")).isNull();

        assertThat(duplicateDetectionService.normalizeInvoiceNumber("INV-2026 / 001"))
                .isEqualTo("inv2026001");
        assertThat(duplicateDetectionService.normalizeInvoiceNumber("inv2026001"))
                .isEqualTo("inv2026001");
        assertThat(duplicateDetectionService.normalizeInvoiceNumber(null)).isNull();
    }

    @Test
    void returnsEmptyListWhenNormalizedKeysAreMissing() {
        Invoice invoice = new Invoice();
        invoice.setNormalizedVendorName("acme inc");
        invoice.setNormalizedInvoiceNumber(null);

        assertThat(duplicateDetectionService.findDuplicates(invoice)).isEmpty();
        verifyNoInteractions(invoiceRepository);
    }

    @Test
    void findsDuplicatesForNewInvoice() {
        UUID existingId = UUID.randomUUID();
        Invoice existing = existingInvoice(existingId);

        Invoice candidate = new Invoice();
        candidate.setNormalizedVendorName("acme inc");
        candidate.setNormalizedInvoiceNumber("inv2026001");

        when(invoiceRepository.findByNormalizedVendorNameAndNormalizedInvoiceNumber("acme inc", "inv2026001"))
                .thenReturn(List.of(existing));

        List<DuplicateWarningDto> warnings = duplicateDetectionService.findDuplicates(candidate);

        assertThat(warnings).hasSize(1);
        assertThat(warnings.get(0).matchingInvoiceId()).isEqualTo(existingId);
        assertThat(warnings.get(0).matchingReviewStatus()).isEqualTo(InvoiceReviewStatus.APPROVED);
        assertThat(warnings.get(0).message()).contains("Reviewer decision required");
    }

    @Test
    void excludesSelfIdWhenCheckingExistingInvoice() {
        UUID selfId = UUID.randomUUID();
        Invoice invoice = existingInvoice(selfId);
        invoice.setNormalizedVendorName("acme inc");
        invoice.setNormalizedInvoiceNumber("inv2026001");

        when(invoiceRepository.findByNormalizedVendorNameAndNormalizedInvoiceNumberAndIdNot(
                "acme inc", "inv2026001", selfId))
                .thenReturn(List.of());

        assertThat(duplicateDetectionService.findDuplicates(invoice)).isEmpty();
        verify(invoiceRepository).findByNormalizedVendorNameAndNormalizedInvoiceNumberAndIdNot(
                "acme inc", "inv2026001", selfId);
    }

    private Invoice existingInvoice(UUID id) {
        Invoice invoice = new Invoice();
        invoice.setId(id);
        invoice.setVendorName("Acme, Inc.");
        invoice.setInvoiceNumber("INV-2026-001");
        invoice.setInvoiceDate(LocalDate.of(2026, 12, 1));
        invoice.setTotalAmount(new BigDecimal("250.00"));
        invoice.setReviewStatus(InvoiceReviewStatus.APPROVED);
        invoice.setCreatedAt(Instant.now());
        return invoice;
    }
}
