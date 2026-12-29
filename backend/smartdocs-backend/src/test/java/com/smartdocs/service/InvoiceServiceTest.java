package com.smartdocs.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.smartdocs.config.UploadProperties;
import com.smartdocs.dto.DuplicateWarningDto;
import com.smartdocs.dto.ExtractedInvoiceData;
import com.smartdocs.dto.ExtractedInvoiceData.ExtractedLineItemData;
import com.smartdocs.dto.InvoiceLineItemRequest;
import com.smartdocs.dto.InvoiceResponse;
import com.smartdocs.dto.InvoiceUpdateRequest;
import com.smartdocs.entity.ExtractionSource;
import com.smartdocs.entity.ExtractionStatus;
import com.smartdocs.entity.Invoice;
import com.smartdocs.entity.InvoiceReviewStatus;
import com.smartdocs.exception.InvoiceNotFoundException;
import com.smartdocs.repository.InvoiceRepository;
import com.smartdocs.service.ai.AiExtractionResult;
import com.smartdocs.service.ai.InvoiceAiExtractor;
import com.smartdocs.service.extraction.DocumentExtractionResult;
import com.smartdocs.service.extraction.DocumentTextExtractionService;
import com.smartdocs.validation.DuplicateDetectionService;
import com.smartdocs.validation.FileUploadValidator;
import com.smartdocs.validation.InvoiceValidationService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private DocumentTextExtractionService textExtractionService;

    @Mock
    private InvoiceAiExtractor aiExtractor;

    private InvoiceService invoiceService;

    @BeforeEach
    void setUp() {
        FileUploadValidator fileUploadValidator = new FileUploadValidator(new UploadProperties());
        InvoiceValidationService validationService = new InvoiceValidationService();
        DuplicateDetectionService duplicateDetectionService = new DuplicateDetectionService(invoiceRepository);
        invoiceService = new InvoiceService(
                invoiceRepository,
                fileUploadValidator,
                textExtractionService,
                aiExtractor,
                validationService,
                duplicateDetectionService
        );
    }

    @Test
    void uploadWithUnconfiguredAiSavesRecordForManualReview() {
        MockMultipartFile pdf = new MockMultipartFile(
                "file", "invoice.pdf", "application/pdf", "%PDF-1.4 content".getBytes());

        when(textExtractionService.extract(any(), any(), any()))
                .thenReturn(new DocumentExtractionResult(true, "Invoice text", ExtractionSource.PDF_TEXT, null));
        when(aiExtractor.extract("Invoice text", "invoice.pdf"))
                .thenReturn(new AiExtractionResult(false, ExtractedInvoiceData.empty(), "AI not configured"));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice inv = invocation.getArgument(0);
            inv.setId(UUID.randomUUID());
            return inv;
        });

        InvoiceResponse response = invoiceService.uploadAndProcess(pdf);

        assertThat(response.extractionStatus()).isEqualTo(ExtractionStatus.AI_UNAVAILABLE);
        assertThat(response.extractionSource()).isEqualTo(ExtractionSource.PDF_TEXT);
        assertThat(response.reviewStatus()).isEqualTo(InvoiceReviewStatus.PENDING_REVIEW);
        assertThat(response.rawExtractedText()).isEqualTo("Invoice text");
        assertThat(response.validationWarnings()).isNotEmpty();
    }

    @Test
    void uploadWithImageAndNoOcrSavesOcrRequiredStatus() {
        MockMultipartFile png = new MockMultipartFile(
                "file", "receipt.png", "image/png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47});

        when(textExtractionService.extract(any(), any(), any()))
                .thenReturn(new DocumentExtractionResult(false, null, ExtractionSource.OCR, "No OCR provider"));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice inv = invocation.getArgument(0);
            inv.setId(UUID.randomUUID());
            return inv;
        });

        InvoiceResponse response = invoiceService.uploadAndProcess(png);

        assertThat(response.extractionStatus()).isEqualTo(ExtractionStatus.OCR_REQUIRED);
        assertThat(response.reviewStatus()).isEqualTo(InvoiceReviewStatus.PENDING_REVIEW);
        assertThat(response.rawExtractedText()).isNull();
    }

    @Test
    void duplicateInvoiceIsFlaggedWithoutAutoRejectingOrApproving() {
        MockMultipartFile pdf = new MockMultipartFile(
                "file", "dup.pdf", "application/pdf", "%PDF-1.4 content".getBytes());

        Invoice existing = new Invoice();
        existing.setId(UUID.randomUUID());
        existing.setVendorName("Acme Inc");
        existing.setInvoiceNumber("INV-100");
        existing.setInvoiceDate(LocalDate.of(2026, 12, 1));
        existing.setTotalAmount(new BigDecimal("110.00"));
        existing.setReviewStatus(InvoiceReviewStatus.APPROVED);
        existing.setCreatedAt(Instant.now());

        ExtractedInvoiceData extracted = new ExtractedInvoiceData(
                "Acme, Inc.",
                "INV 100",
                LocalDate.of(2026, 12, 2),
                null,
                "USD",
                new BigDecimal("100.00"),
                new BigDecimal("10.00"),
                new BigDecimal("110.00"),
                List.of(new ExtractedLineItemData("Service", BigDecimal.ONE, new BigDecimal("100.00"), new BigDecimal("100.00")))
        );

        when(textExtractionService.extract(any(), any(), any()))
                .thenReturn(new DocumentExtractionResult(true, "Invoice text", ExtractionSource.PDF_TEXT, null));
        when(aiExtractor.extract("Invoice text", "dup.pdf"))
                .thenReturn(new AiExtractionResult(true, extracted, null));
        when(invoiceRepository.findByNormalizedVendorNameAndNormalizedInvoiceNumber("acme inc", "inv100"))
                .thenReturn(List.of(existing));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(invocation -> {
            Invoice inv = invocation.getArgument(0);
            inv.setId(UUID.randomUUID());
            return inv;
        });

        InvoiceResponse response = invoiceService.uploadAndProcess(pdf);

        assertThat(response.extractionStatus()).isEqualTo(ExtractionStatus.EXTRACTED);
        assertThat(response.reviewStatus()).isEqualTo(InvoiceReviewStatus.PENDING_REVIEW);
        assertThat(response.possibleDuplicate()).isTrue();
        assertThat(response.duplicateWarnings())
                .extracting(DuplicateWarningDto::matchingInvoiceId)
                .containsExactly(existing.getId());
        assertThat(response.validationWarnings()).isEmpty();
    }

    @Test
    void manualUpdateReplacesLineItemsAndRecomputesValidation() {
        UUID id = UUID.randomUUID();
        Invoice existing = new Invoice();
        existing.setId(id);
        existing.setOriginalFilename("invoice.pdf");
        existing.setContentType("application/pdf");
        existing.setFileSizeBytes(100L);
        existing.setExtractionStatus(ExtractionStatus.AI_UNAVAILABLE);
        existing.setReviewStatus(InvoiceReviewStatus.PENDING_REVIEW);

        when(invoiceRepository.findById(id)).thenReturn(Optional.of(existing));
        when(invoiceRepository.findByNormalizedVendorNameAndNormalizedInvoiceNumberAndIdNot(
                "beta llc", "inv200", id))
                .thenReturn(List.of());
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InvoiceUpdateRequest request = new InvoiceUpdateRequest(
                "Beta LLC",
                "INV-200",
                LocalDate.of(2026, 12, 10),
                LocalDate.of(2026, 12, 25),
                "USD",
                new BigDecimal("200.00"),
                new BigDecimal("20.00"),
                new BigDecimal("220.00"),
                InvoiceReviewStatus.APPROVED,
                "Verified against PO #42",
                List.of(new InvoiceLineItemRequest(
                        "Hardware",
                        new BigDecimal("2"),
                        new BigDecimal("100.00"),
                        new BigDecimal("200.00")
                ))
        );

        InvoiceResponse response = invoiceService.updateInvoice(id, request);

        assertThat(response.reviewStatus()).isEqualTo(InvoiceReviewStatus.APPROVED);
        assertThat(response.reviewerNotes()).isEqualTo("Verified against PO #42");
        assertThat(response.lineItems()).hasSize(1);
        assertThat(response.validationWarnings()).isEmpty();
        assertThat(response.possibleDuplicate()).isFalse();
    }

    @Test
    void getMissingInvoiceThrowsNotFound() {
        UUID id = UUID.randomUUID();
        when(invoiceRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> invoiceService.getInvoice(id))
                .isInstanceOf(InvoiceNotFoundException.class);
    }
}
