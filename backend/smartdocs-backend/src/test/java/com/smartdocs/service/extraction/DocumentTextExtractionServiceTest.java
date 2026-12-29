package com.smartdocs.service.extraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smartdocs.config.UploadProperties;
import com.smartdocs.entity.ExtractionSource;
import com.smartdocs.exception.InvalidDocumentException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

class DocumentTextExtractionServiceTest {

    private final UploadProperties properties = new UploadProperties();
    private final DocumentTextExtractionService service = new DocumentTextExtractionService(
            new UnconfiguredOcrProvider(),
            properties
    );

    @Test
    void extractsSelectableTextFromPdfUsingPdfBox() throws IOException {
        byte[] pdfBytes = createPdfWithText("Invoice INV-2026-001 from Acme Supplies Inc. Total: 110.00 USD");

        DocumentExtractionResult result = service.extract(pdfBytes, "application/pdf", "invoice.pdf");

        assertThat(result.textAvailable()).isTrue();
        assertThat(result.source()).isEqualTo(ExtractionSource.PDF_TEXT);
        assertThat(result.text()).contains("INV-2026-001").contains("Acme Supplies Inc.");
    }

    @Test
    void imageOnlyPdfReportsOcrUnavailableWhenNoProviderConfigured() throws IOException {
        byte[] blankPdf = createBlankPdf();

        DocumentExtractionResult result = service.extract(blankPdf, "application/pdf", "scan.pdf");

        assertThat(result.textAvailable()).isFalse();
        assertThat(result.source()).isEqualTo(ExtractionSource.OCR);
        assertThat(result.text()).isNull();
        assertThat(result.note()).contains("No OCR/vision provider is configured");
    }

    @Test
    void imageUploadReportsOcrUnavailableWhenNoProviderConfigured() {
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};

        DocumentExtractionResult result = service.extract(pngBytes, "image/png", "receipt.png");

        assertThat(result.textAvailable()).isFalse();
        assertThat(result.source()).isEqualTo(ExtractionSource.OCR);
        assertThat(result.note()).contains("OCR");
    }

    @Test
    void corruptedPdfThrowsInvalidDocumentException() {
        assertThatThrownBy(() -> service.extract("%PDF-broken".getBytes(), "application/pdf", "corrupt.pdf"))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("Unable to read PDF");
    }

    private byte[] createPdfWithText(String text) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                contentStream.beginText();
                contentStream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                contentStream.newLineAtOffset(50, 700);
                contentStream.showText(text);
                contentStream.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private byte[] createBlankPdf() throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            document.save(out);
            return out.toByteArray();
        }
    }
}
