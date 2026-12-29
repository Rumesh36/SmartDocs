package com.smartdocs.service;

import com.smartdocs.dto.DuplicateWarningDto;
import com.smartdocs.dto.ExtractedInvoiceData;
import com.smartdocs.dto.ExtractedInvoiceData.ExtractedLineItemData;
import com.smartdocs.dto.InvoiceLineItemDto;
import com.smartdocs.dto.InvoiceLineItemRequest;
import com.smartdocs.dto.InvoiceResponse;
import com.smartdocs.dto.InvoiceSummaryResponse;
import com.smartdocs.dto.InvoiceUpdateRequest;
import com.smartdocs.dto.ValidationWarningDto;
import com.smartdocs.entity.ExtractionStatus;
import com.smartdocs.entity.Invoice;
import com.smartdocs.entity.InvoiceLineItem;
import com.smartdocs.entity.InvoiceReviewStatus;
import com.smartdocs.exception.InvoiceNotFoundException;
import com.smartdocs.repository.InvoiceRepository;
import com.smartdocs.service.ai.AiExtractionResult;
import com.smartdocs.service.ai.InvoiceAiExtractor;
import com.smartdocs.service.extraction.DocumentExtractionResult;
import com.smartdocs.service.extraction.DocumentTextExtractionService;
import com.smartdocs.validation.DuplicateDetectionService;
import com.smartdocs.validation.FileUploadValidator;
import com.smartdocs.validation.FileUploadValidator.ValidatedUpload;
import com.smartdocs.validation.InvoiceValidationService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final FileUploadValidator fileUploadValidator;
    private final DocumentTextExtractionService textExtractionService;
    private final InvoiceAiExtractor aiExtractor;
    private final InvoiceValidationService validationService;
    private final DuplicateDetectionService duplicateDetectionService;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            FileUploadValidator fileUploadValidator,
            DocumentTextExtractionService textExtractionService,
            InvoiceAiExtractor aiExtractor,
            InvoiceValidationService validationService,
            DuplicateDetectionService duplicateDetectionService
    ) {
        this.invoiceRepository = invoiceRepository;
        this.fileUploadValidator = fileUploadValidator;
        this.textExtractionService = textExtractionService;
        this.aiExtractor = aiExtractor;
        this.validationService = validationService;
        this.duplicateDetectionService = duplicateDetectionService;
    }

    @Transactional
    public InvoiceResponse uploadAndProcess(MultipartFile file) {
        ValidatedUpload upload = fileUploadValidator.validate(file);

        Invoice invoice = new Invoice();
        invoice.setOriginalFilename(upload.filename());
        invoice.setContentType(upload.contentType());
        invoice.setFileSizeBytes(upload.fileSizeBytes());
        invoice.setReviewStatus(InvoiceReviewStatus.PENDING_REVIEW);

        DocumentExtractionResult textResult = textExtractionService.extract(
                upload.content(),
                upload.contentType(),
                upload.filename()
        );
        invoice.setExtractionSource(textResult.source());
        invoice.setRawExtractedText(textResult.text());

        if (!textResult.textAvailable()) {
            invoice.setExtractionStatus(ExtractionStatus.OCR_REQUIRED);
            invoice.setExtractionNote(textResult.note());
        } else {
            AiExtractionResult aiResult = aiExtractor.extract(textResult.text(), upload.filename());
            if (!aiResult.available()) {
                invoice.setExtractionStatus(ExtractionStatus.AI_UNAVAILABLE);
                invoice.setExtractionNote(combineNotes(textResult.note(), aiResult.note()));
            } else {
                applyExtractedData(invoice, aiResult.data());
                invoice.setExtractionStatus(determineExtractionStatus(aiResult.data()));
                invoice.setExtractionNote(combineNotes(textResult.note(), aiResult.note()));
            }
        }

        updateNormalizedKeys(invoice);
        List<DuplicateWarningDto> duplicates = duplicateDetectionService.findDuplicates(invoice);
        applyDuplicateFlags(invoice, duplicates);

        Invoice saved = invoiceRepository.save(invoice);
        List<ValidationWarningDto> warnings = validationService.validate(saved);

        return toDetailResponse(saved, warnings, duplicates);
    }

    @Transactional(readOnly = true)
    public List<InvoiceSummaryResponse> listInvoices(InvoiceReviewStatus reviewStatus) {
        List<Invoice> invoices = reviewStatus == null
                ? invoiceRepository.findAllByOrderByCreatedAtDesc()
                : invoiceRepository.findByReviewStatusOrderByCreatedAtDesc(reviewStatus);

        return invoices.stream()
                .map(invoice -> {
                    List<ValidationWarningDto> warnings = validationService.validate(invoice);
                    List<DuplicateWarningDto> duplicates = duplicateDetectionService.findDuplicates(invoice);
                    return toSummaryResponse(invoice, warnings, duplicates);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(UUID id) {
        Invoice invoice = findInvoiceOrThrow(id);
        List<ValidationWarningDto> warnings = validationService.validate(invoice);
        List<DuplicateWarningDto> duplicates = duplicateDetectionService.findDuplicates(invoice);
        return toDetailResponse(invoice, warnings, duplicates);
    }

    @Transactional
    public InvoiceResponse updateInvoice(UUID id, InvoiceUpdateRequest request) {
        Invoice invoice = findInvoiceOrThrow(id);

        invoice.setVendorName(trimToNull(request.vendorName()));
        invoice.setInvoiceNumber(trimToNull(request.invoiceNumber()));
        invoice.setInvoiceDate(request.invoiceDate());
        invoice.setDueDate(request.dueDate());
        invoice.setCurrency(trimToNull(request.currency()));
        invoice.setSubtotal(request.subtotal());
        invoice.setTaxAmount(request.taxAmount());
        invoice.setTotalAmount(request.totalAmount());
        invoice.setReviewerNotes(trimToNull(request.reviewerNotes()));

        if (request.reviewStatus() != null) {
            invoice.setReviewStatus(request.reviewStatus());
        }

        if (request.lineItems() != null) {
            List<InvoiceLineItem> updatedItems = new ArrayList<>();
            for (InvoiceLineItemRequest itemRequest : request.lineItems()) {
                InvoiceLineItem item = new InvoiceLineItem();
                item.setDescription(trimToNull(itemRequest.description()));
                item.setQuantity(itemRequest.quantity());
                item.setUnitPrice(itemRequest.unitPrice());
                item.setLineTotal(itemRequest.lineTotal());
                updatedItems.add(item);
            }
            invoice.replaceLineItems(updatedItems);
        }

        updateNormalizedKeys(invoice);
        List<DuplicateWarningDto> duplicates = duplicateDetectionService.findDuplicates(invoice);
        applyDuplicateFlags(invoice, duplicates);

        Invoice saved = invoiceRepository.save(invoice);
        List<ValidationWarningDto> warnings = validationService.validate(saved);

        return toDetailResponse(saved, warnings, duplicates);
    }

    private Invoice findInvoiceOrThrow(UUID id) {
        return invoiceRepository.findById(id)
                .orElseThrow(() -> new InvoiceNotFoundException(id));
    }

    private void applyExtractedData(Invoice invoice, ExtractedInvoiceData data) {
        if (data == null) {
            return;
        }
        invoice.setVendorName(trimToNull(data.vendorName()));
        invoice.setInvoiceNumber(trimToNull(data.invoiceNumber()));
        invoice.setInvoiceDate(data.invoiceDate());
        invoice.setDueDate(data.dueDate());
        invoice.setCurrency(trimToNull(data.currency()));
        invoice.setSubtotal(data.subtotal());
        invoice.setTaxAmount(data.taxAmount());
        invoice.setTotalAmount(data.totalAmount());

        List<InvoiceLineItem> items = new ArrayList<>();
        if (data.lineItems() != null) {
            for (ExtractedLineItemData itemData : data.lineItems()) {
                InvoiceLineItem item = new InvoiceLineItem();
                item.setDescription(trimToNull(itemData.description()));
                item.setQuantity(itemData.quantity());
                item.setUnitPrice(itemData.unitPrice());
                item.setLineTotal(itemData.lineTotal());
                items.add(item);
            }
        }
        invoice.replaceLineItems(items);
    }

    private ExtractionStatus determineExtractionStatus(ExtractedInvoiceData data) {
        if (data == null) {
            return ExtractionStatus.PARTIAL;
        }
        boolean hasCoreFields = data.vendorName() != null && !data.vendorName().isBlank()
                && data.invoiceNumber() != null && !data.invoiceNumber().isBlank()
                && data.invoiceDate() != null
                && data.totalAmount() != null;
        return hasCoreFields ? ExtractionStatus.EXTRACTED : ExtractionStatus.PARTIAL;
    }

    private void updateNormalizedKeys(Invoice invoice) {
        invoice.setNormalizedVendorName(duplicateDetectionService.normalizeVendorName(invoice.getVendorName()));
        invoice.setNormalizedInvoiceNumber(duplicateDetectionService.normalizeInvoiceNumber(invoice.getInvoiceNumber()));
    }

    private void applyDuplicateFlags(Invoice invoice, List<DuplicateWarningDto> duplicates) {
        boolean hasDuplicates = !duplicates.isEmpty();
        invoice.setPossibleDuplicate(hasDuplicates);
        invoice.setDuplicateOfInvoiceId(hasDuplicates ? duplicates.get(0).matchingInvoiceId() : null);
    }

    private InvoiceResponse toDetailResponse(
            Invoice invoice,
            List<ValidationWarningDto> warnings,
            List<DuplicateWarningDto> duplicates
    ) {
        List<InvoiceLineItemDto> lineItems = invoice.getLineItems().stream()
                .map(item -> new InvoiceLineItemDto(
                        item.getId(),
                        item.getLineOrder(),
                        item.getDescription(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getLineTotal()
                ))
                .toList();

        return new InvoiceResponse(
                invoice.getId(),
                invoice.getOriginalFilename(),
                invoice.getContentType(),
                invoice.getFileSizeBytes(),
                invoice.getExtractionSource(),
                invoice.getExtractionStatus(),
                invoice.getExtractionNote(),
                invoice.getVendorName(),
                invoice.getInvoiceNumber(),
                invoice.getInvoiceDate(),
                invoice.getDueDate(),
                invoice.getCurrency(),
                invoice.getSubtotal(),
                invoice.getTaxAmount(),
                invoice.getTotalAmount(),
                invoice.getRawExtractedText(),
                invoice.getReviewStatus(),
                invoice.getReviewerNotes(),
                lineItems,
                warnings,
                invoice.isPossibleDuplicate(),
                duplicates,
                invoice.getCreatedAt(),
                invoice.getUpdatedAt()
        );
    }

    private InvoiceSummaryResponse toSummaryResponse(
            Invoice invoice,
            List<ValidationWarningDto> warnings,
            List<DuplicateWarningDto> duplicates
    ) {
        return new InvoiceSummaryResponse(
                invoice.getId(),
                invoice.getOriginalFilename(),
                invoice.getContentType(),
                invoice.getExtractionStatus(),
                invoice.getVendorName(),
                invoice.getInvoiceNumber(),
                invoice.getInvoiceDate(),
                invoice.getDueDate(),
                invoice.getCurrency(),
                invoice.getSubtotal(),
                invoice.getTaxAmount(),
                invoice.getTotalAmount(),
                invoice.getReviewStatus(),
                invoice.isPossibleDuplicate() || !duplicates.isEmpty(),
                warnings.size(),
                duplicates.size(),
                invoice.getCreatedAt(),
                invoice.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String combineNotes(String first, String second) {
        boolean hasFirst = first != null && !first.isBlank();
        boolean hasSecond = second != null && !second.isBlank();
        if (hasFirst && hasSecond) {
            return first.trim() + " " + second.trim();
        }
        if (hasFirst) {
            return first.trim();
        }
        if (hasSecond) {
            return second.trim();
        }
        return null;
    }
    @Transactional
    public void deleteInvoice(UUID id) {
        Invoice invoice = findInvoiceOrThrow(id);
        invoiceRepository.delete(invoice);
    }
}
