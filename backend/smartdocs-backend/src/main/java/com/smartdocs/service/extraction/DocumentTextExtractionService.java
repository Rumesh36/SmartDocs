package com.smartdocs.service.extraction;

import com.smartdocs.config.UploadProperties;
import com.smartdocs.entity.ExtractionSource;
import com.smartdocs.exception.InvalidDocumentException;
import java.io.IOException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

@Service
public class DocumentTextExtractionService {

    private static final String PDF_CONTENT_TYPE = "application/pdf";

    private final OcrProvider ocrProvider;
    private final UploadProperties uploadProperties;

    public DocumentTextExtractionService(OcrProvider ocrProvider, UploadProperties uploadProperties) {
        this.ocrProvider = ocrProvider;
        this.uploadProperties = uploadProperties;
    }

    public DocumentExtractionResult extract(byte[] content, String contentType, String filename) {
        if (PDF_CONTENT_TYPE.equalsIgnoreCase(contentType)) {
            return extractFromPdf(content, contentType, filename);
        }
        return extractWithOcr(
                content,
                contentType,
                filename,
                "Image uploads require an OCR/vision provider."
        );
    }

    private DocumentExtractionResult extractFromPdf(byte[] content, String contentType, String filename) {
        String extractedText;
        try (PDDocument document = Loader.loadPDF(content)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            extractedText = stripper.getText(document);
        } catch (IOException ex) {
            throw new InvalidDocumentException("Unable to read PDF document. The file may be corrupted or encrypted.", ex);
        }

        String trimmed = extractedText == null ? "" : extractedText.trim();
        if (trimmed.length() >= uploadProperties.getMinSelectablePdfTextLength()) {
            return new DocumentExtractionResult(true, trimmed, ExtractionSource.PDF_TEXT, null);
        }

        return extractWithOcr(
                content,
                contentType,
                filename,
                "PDF contains no sufficient selectable text and appears to be scanned or image-only."
        );
    }

    private DocumentExtractionResult extractWithOcr(
            byte[] content,
            String contentType,
            String filename,
            String reason
    ) {
        OcrResult ocrResult = ocrProvider.extractText(content, contentType, filename);
        if (ocrResult.available() && ocrResult.text() != null && !ocrResult.text().isBlank()) {
            return new DocumentExtractionResult(
                    true,
                    ocrResult.text().trim(),
                    ExtractionSource.OCR,
                    ocrResult.note()
            );
        }

        String note = ocrResult.note() == null || ocrResult.note().isBlank()
                ? reason + " OCR extraction did not produce text."
                : reason + " " + ocrResult.note();
        return new DocumentExtractionResult(false, null, ExtractionSource.OCR, note);
    }
}
