package com.smartdocs.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartdocs.config.UploadProperties;
import com.smartdocs.dto.InvoiceLineItemRequest;
import com.smartdocs.dto.InvoiceResponse;
import com.smartdocs.dto.InvoiceSummaryResponse;
import com.smartdocs.dto.InvoiceUpdateRequest;
import com.smartdocs.entity.ExtractionSource;
import com.smartdocs.entity.ExtractionStatus;
import com.smartdocs.entity.Invoice;
import com.smartdocs.entity.InvoiceLineItem;
import com.smartdocs.entity.InvoiceReviewStatus;
import com.smartdocs.repository.InvoiceRepository;
import com.smartdocs.service.ai.InvoiceAiExtractor;
import com.smartdocs.service.extraction.DocumentTextExtractionService;
import com.smartdocs.validation.DuplicateDetectionService;
import com.smartdocs.validation.FileUploadValidator;
import com.smartdocs.validation.InvoiceValidationService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class InvoiceGetHangRegressionTest {

    @Test
    void hibernateShowSqlIsDisabledByDefaultToPreventStdoutLockHang() throws Exception {
        YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
        List<PropertySource<?>> sources = loader.load(
                "application",
                new ClassPathResource("application.yml")
        );

        MockEnvironment environment = new MockEnvironment();
        for (PropertySource<?> source : sources) {
            environment.getPropertySources().addLast(source);
        }

        assertThat(environment.getProperty("spring.jpa.show-sql", Boolean.class)).isFalse();
        assertThat(environment.getProperty("spring.jpa.properties.hibernate.format_sql", Boolean.class)).isFalse();
    }

    @Test
    void getListAndUpdateCompletePromptlyWithoutRecursionOrBlocking() {
        UUID invoiceId = UUID.randomUUID();
        UUID duplicateId = UUID.randomUUID();

        Invoice invoice = sampleInvoice(invoiceId, "Acme Inc.", "INV-100");
        Invoice duplicate = sampleInvoice(duplicateId, "Acme, Inc.", "INV 100");

        InvoiceRepository repository = mock(InvoiceRepository.class);
        when(repository.findById(invoiceId)).thenReturn(Optional.of(invoice));
        when(repository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(invoice, duplicate));
        when(repository.findByNormalizedVendorNameAndNormalizedInvoiceNumberAndIdNot(
                "acme inc", "inv100", invoiceId))
                .thenReturn(List.of(duplicate));
        when(repository.findByNormalizedVendorNameAndNormalizedInvoiceNumberAndIdNot(
                "acme inc", "inv100", duplicateId))
                .thenReturn(List.of(invoice));
        when(repository.save(any(Invoice.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InvoiceService service = new InvoiceService(
                repository,
                new FileUploadValidator(new UploadProperties()),
                mock(DocumentTextExtractionService.class),
                mock(InvoiceAiExtractor.class),
                new InvoiceValidationService(),
                new DuplicateDetectionService(repository)
        );

        assertTimeoutPreemptively(Duration.ofSeconds(3), () -> {
            ExecutorService executor = Executors.newFixedThreadPool(4);
            try {
                List<Callable<InvoiceResponse>> calls = List.of(
                        () -> service.getInvoice(invoiceId),
                        () -> service.getInvoice(invoiceId),
                        () -> service.getInvoice(invoiceId),
                        () -> service.getInvoice(invoiceId)
                );
                List<Future<InvoiceResponse>> futures = executor.invokeAll(calls);
                for (Future<InvoiceResponse> future : futures) {
                    InvoiceResponse response = future.get();
                    assertThat(response.id()).isEqualTo(invoiceId);
                    assertThat(response.lineItems()).hasSize(1);
                    assertThat(response.possibleDuplicate()).isTrue();
                    assertThat(response.duplicateWarnings()).hasSize(1);
                }

                List<InvoiceSummaryResponse> list = service.listInvoices(null);
                assertThat(list).hasSize(2);

                InvoiceUpdateRequest update = new InvoiceUpdateRequest(
                        "Acme Inc.",
                        "INV-100",
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31),
                        "USD",
                        new BigDecimal("150.00"),
                        new BigDecimal("15.00"),
                        new BigDecimal("165.00"),
                        InvoiceReviewStatus.PENDING_REVIEW,
                        "Line items updated",
                        List.of(new InvoiceLineItemRequest(
                                "Updated item",
                                new BigDecimal("3"),
                                new BigDecimal("50.00"),
                                new BigDecimal("150.00")
                        ))
                );
                InvoiceResponse updated = service.updateInvoice(invoiceId, update);
                assertThat(updated.lineItems()).hasSize(1);
                assertThat(updated.lineItems().get(0).description()).isEqualTo("Updated item");
                assertThat(updated.validationWarnings()).isEmpty();
            } finally {
                executor.shutdownNow();
            }
        });
    }

    private Invoice sampleInvoice(UUID id, String vendorName, String invoiceNumber) {
        Invoice invoice = new Invoice();
        invoice.setId(id);
        invoice.setOriginalFilename("sample.pdf");
        invoice.setContentType("application/pdf");
        invoice.setFileSizeBytes(1200L);
        invoice.setExtractionSource(ExtractionSource.PDF_TEXT);
        invoice.setExtractionStatus(ExtractionStatus.EXTRACTED);
        invoice.setVendorName(vendorName);
        invoice.setNormalizedVendorName("acme inc");
        invoice.setInvoiceNumber(invoiceNumber);
        invoice.setNormalizedInvoiceNumber("inv100");
        invoice.setInvoiceDate(LocalDate.of(2026, 12, 1));
        invoice.setDueDate(LocalDate.of(2026, 12, 31));
        invoice.setCurrency("USD");
        invoice.setSubtotal(new BigDecimal("100.00"));
        invoice.setTaxAmount(new BigDecimal("10.00"));
        invoice.setTotalAmount(new BigDecimal("110.00"));
        invoice.setReviewStatus(InvoiceReviewStatus.PENDING_REVIEW);
        invoice.setPossibleDuplicate(true);
        invoice.setCreatedAt(Instant.now());
        invoice.setUpdatedAt(Instant.now());

        InvoiceLineItem item = new InvoiceLineItem();
        item.setId(UUID.randomUUID());
        item.setDescription("Service");
        item.setQuantity(BigDecimal.ONE);
        item.setUnitPrice(new BigDecimal("100.00"));
        item.setLineTotal(new BigDecimal("100.00"));
        invoice.replaceLineItems(List.of(item));
        return invoice;
    }
}
