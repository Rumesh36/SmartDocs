package com.smartdocs.service.extraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.smartdocs.config.OcrProperties;
import com.smartdocs.config.UploadProperties;
import com.smartdocs.entity.ExtractionSource;
import com.smartdocs.service.extraction.TesseractExecutionException.Reason;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TesseractOcrProviderTest {

    @TempDir
    Path tempDir;

    private Path fakeExecutable;
    private OcrProperties ocrProperties;
    private TesseractCommandRunner commandRunner;
    private TesseractOcrProvider provider;

    @BeforeEach
    void setUp() throws IOException {
        fakeExecutable = tempDir.resolve("fake-tesseract");
        Files.writeString(fakeExecutable, "#!/bin/sh\n");
        fakeExecutable.toFile().setExecutable(true);

        ocrProperties = new OcrProperties();
        ocrProperties.setProvider("tesseract");
        ocrProperties.setTesseractPath(fakeExecutable.toString());
        ocrProperties.setLanguage("eng");
        ocrProperties.setTimeoutSeconds(15);
        ocrProperties.setPdfRenderDpi(150);
        ocrProperties.setMaxPdfPages(10);

        commandRunner = mock(TesseractCommandRunner.class);
        provider = new TesseractOcrProvider(ocrProperties, commandRunner);
    }

    @Test
    void extractsTextFromPngAndJpegImagesAndCleansUpTempFile() throws IOException {
        byte[] pngBytes = createInvoiceImageBytes("INVOICE 100", "png");
        List<Path> seenPaths = new ArrayList<>();

        when(commandRunner.run(any(Path.class), eq(fakeExecutable.toString()), eq("eng"), eq(Duration.ofSeconds(15))))
                .thenAnswer(invocation -> {
                    Path imageFile = invocation.getArgument(0);
                    assertThat(Files.exists(imageFile)).isTrue();
                    seenPaths.add(imageFile);
                    return "Vendor: Acme Corp\nInvoice: INV-100\n";
                });

        OcrResult pngResult = provider.extractText(pngBytes, "image/png", "invoice.png");
        assertThat(pngResult.available()).isTrue();
        assertThat(pngResult.text()).isEqualTo("Vendor: Acme Corp\nInvoice: INV-100");
        assertThat(pngResult.note()).isNull();
        assertThat(seenPaths.get(0)).doesNotExist();
        assertThat(seenPaths.get(0).getParent()).doesNotExist();

        byte[] jpgBytes = createInvoiceImageBytes("INVOICE 200", "jpg");
        OcrResult jpgResult = provider.extractText(jpgBytes, "image/jpeg", "invoice.jpg");
        assertThat(jpgResult.available()).isTrue();
        assertThat(seenPaths.get(1).toString()).endsWith(".jpg");
        assertThat(seenPaths.get(1)).doesNotExist();
    }

    @Test
    void scannedMultiPagePdfPreservesPageOrderAndCleansUpTempFiles() throws IOException {
        byte[] pdfBytes = createBlankPdf(2);
        List<Path> seenPages = new ArrayList<>();

        when(commandRunner.run(any(Path.class), eq(fakeExecutable.toString()), eq("eng"), eq(Duration.ofSeconds(15))))
                .thenAnswer(invocation -> {
                    Path pageFile = invocation.getArgument(0);
                    assertThat(Files.exists(pageFile)).isTrue();
                    seenPages.add(pageFile);
                    return seenPages.size() == 1 ? "Page one header" : "Page two total: 250.00";
                });

        OcrResult result = provider.extractText(pdfBytes, "application/pdf", "scanned.pdf");

        assertThat(result.available()).isTrue();
        assertThat(result.text()).isEqualTo(
                "--- Page 1 ---\nPage one header\n\n--- Page 2 ---\nPage two total: 250.00"
        );
        assertThat(seenPages).hasSize(2);
        assertThat(seenPages.get(0).getFileName().toString()).isEqualTo("page-1.png");
        assertThat(seenPages.get(1).getFileName().toString()).isEqualTo("page-2.png");
        for (Path seen : seenPages) {
            assertThat(seen).doesNotExist();
            assertThat(seen.getParent()).doesNotExist();
        }
    }

    @Test
    void singlePageScannedPdfReturnsTextWithoutPageHeader() throws IOException {
        byte[] pdfBytes = createBlankPdf(1);

        when(commandRunner.run(any(Path.class), eq(fakeExecutable.toString()), eq("eng"), any(Duration.class)))
                .thenReturn("  Single page invoice text  ");

        OcrResult result = provider.extractText(pdfBytes, "application/pdf", "single.pdf");

        assertThat(result.available()).isTrue();
        assertThat(result.text()).isEqualTo("Single page invoice text");
    }

    @Test
    void emptyOcrOutputReturnsUnavailableWithoutFabricatedText() throws IOException {
        byte[] pngBytes = createInvoiceImageBytes("BLANK", "png");

        when(commandRunner.run(any(Path.class), eq(fakeExecutable.toString()), eq("eng"), any(Duration.class)))
                .thenReturn("   \n\t  ");

        OcrResult result = provider.extractText(pngBytes, "image/png", "blank.png");

        assertThat(result.available()).isFalse();
        assertThat(result.text()).isNull();
        assertThat(result.note()).contains("did not detect any readable text");
    }

    @Test
    void timeoutAndExecutionFailuresReturnGracefulUnavailableResult() throws IOException {
        byte[] pdfBytes = createBlankPdf(2);

        when(commandRunner.run(any(Path.class), any(), any(), any()))
                .thenThrow(new TesseractExecutionException(
                        Reason.TIMEOUT, "Tesseract OCR timed out after 15 seconds."));

        OcrResult timeoutResult = provider.extractText(pdfBytes, "application/pdf", "slow.pdf");
        assertThat(timeoutResult.available()).isFalse();
        assertThat(timeoutResult.text()).isNull();
        assertThat(timeoutResult.note()).contains("page 1 of 2").contains("timed out");

        when(commandRunner.run(any(Path.class), any(), any(), any()))
                .thenReturn("Page 1 ok")
                .thenThrow(new TesseractExecutionException(
                        Reason.FAILED, "Tesseract OCR failed with exit code 1: error reading image"));

        OcrResult secondPageFailure = provider.extractText(pdfBytes, "application/pdf", "broken.pdf");
        assertThat(secondPageFailure.available()).isFalse();
        assertThat(secondPageFailure.text()).isNull();
        assertThat(secondPageFailure.note()).contains("page 2 of 2").contains("exit code 1");
    }

    @Test
    void missingExecutableReturnsUnavailableWithoutCallingRunner() throws IOException {
        ocrProperties.setTesseractPath(tempDir.resolve("does-not-exist").toString());
        byte[] pngBytes = createInvoiceImageBytes("TEST", "png");

        assertThat(provider.isConfigured()).isFalse();
        OcrResult result = provider.extractText(pngBytes, "image/png", "invoice.png");

        assertThat(result.available()).isFalse();
        assertThat(result.text()).isNull();
        assertThat(result.note()).contains("not found or is not executable");
        verifyNoInteractions(commandRunner);
    }

    @Test
    void maxPdfPagesLimitIsEnforcedWithHonestNote() throws IOException {
        ocrProperties.setMaxPdfPages(2);
        byte[] pdfBytes = createBlankPdf(3);

        when(commandRunner.run(any(Path.class), any(), any(), any()))
                .thenReturn("Page content");

        OcrResult result = provider.extractText(pdfBytes, "application/pdf", "long.pdf");

        assertThat(result.available()).isTrue();
        assertThat(result.text()).contains("--- Page 1 ---").contains("--- Page 2 ---").doesNotContain("--- Page 3 ---");
        assertThat(result.note()).contains("first 2 pages");
    }

    @Test
    void selectableTextPdfStillUsesPdfBoxAndDoesNotInvokeOcr() throws IOException {
        OcrProvider mockOcr = mock(OcrProvider.class);
        DocumentTextExtractionService extractionService = new DocumentTextExtractionService(
                mockOcr, new UploadProperties());

        byte[] selectablePdf = createSelectableTextPdf("Invoice INV-777 Acme Supplies Total 99.00 USD");

        DocumentExtractionResult result = extractionService.extract(
                selectablePdf, "application/pdf", "digital.pdf");

        assertThat(result.textAvailable()).isTrue();
        assertThat(result.source()).isEqualTo(ExtractionSource.PDF_TEXT);
        assertThat(result.text()).contains("INV-777");
        verifyNoInteractions(mockOcr);
    }

    @Test
    void scannedPdfUsesTesseractOcrThroughExtractionService() throws IOException {
        byte[] scannedPdf = createBlankPdf(1);
        when(commandRunner.run(any(Path.class), any(), any(), any()))
                .thenReturn("Invoice INV-888 Scanned Vendor Total 42.00 USD");

        DocumentTextExtractionService extractionService = new DocumentTextExtractionService(
                provider, new UploadProperties());

        DocumentExtractionResult result = extractionService.extract(
                scannedPdf, "application/pdf", "scanned.pdf");

        assertThat(result.textAvailable()).isTrue();
        assertThat(result.source()).isEqualTo(ExtractionSource.OCR);
        assertThat(result.text()).contains("INV-888");
        verify(commandRunner).run(any(Path.class), eq(fakeExecutable.toString()), eq("eng"), any(Duration.class));
    }

    @Test
    void realLocalTesseractSmokeTestOnGeneratedImageAndScannedPdf() throws IOException {
        Path systemTesseract = Path.of("/usr/bin/tesseract");
        Assumptions.assumeTrue(Files.isExecutable(systemTesseract),
                "Skipping real Tesseract test: /usr/bin/tesseract not executable");

        OcrProperties realProps = new OcrProperties();
        realProps.setProvider("tesseract");
        realProps.setTesseractPath(systemTesseract.toString());
        realProps.setLanguage("eng");
        realProps.setTimeoutSeconds(30);
        realProps.setPdfRenderDpi(200);

        TesseractOcrProvider realProvider = new TesseractOcrProvider(
                realProps, new ProcessBuilderTesseractCommandRunner());

        byte[] pngBytes = createInvoiceImageBytes("INVOICE INV-2026-555 TOTAL 150.00", "png");
        OcrResult imageResult = realProvider.extractText(pngBytes, "image/png", "sample.png");
        assertThat(imageResult.available()).isTrue();
        assertThat(imageResult.text()).contains("INV-2026-555").contains("150.00");

        byte[] scannedPdf = createImageOnlyPdfFromImage(createInvoiceImage("ACME SCAN TOTAL 299.50"));
        DocumentTextExtractionService service = new DocumentTextExtractionService(
                realProvider, new UploadProperties());
        DocumentExtractionResult pdfResult = service.extract(scannedPdf, "application/pdf", "scan.pdf");
        assertThat(pdfResult.textAvailable()).isTrue();
        assertThat(pdfResult.source()).isEqualTo(ExtractionSource.OCR);
        assertThat(pdfResult.text()).contains("299.50");
    }

    private BufferedImage createInvoiceImage(String text) {
        BufferedImage image = new BufferedImage(1200, 220, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        g.setColor(Color.BLACK);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 42));
        g.drawString(text, 40, 120);
        g.dispose();
        return image;
    }

    private byte[] createInvoiceImageBytes(String text, String format) throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(createInvoiceImage(text), format, out);
            return out.toByteArray();
        }
    }

    private byte[] createImageOnlyPdfFromImage(BufferedImage image) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.LETTER);
            document.addPage(page);
            PDImageXObject pdImage = LosslessFactory.createFromImage(document, image);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                contentStream.drawImage(pdImage, 36, 580, 540, 100);
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private byte[] createBlankPdf(int pageCount) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < pageCount; i++) {
                document.addPage(new PDPage());
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private byte[] createSelectableTextPdf(String text) throws IOException {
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
}
