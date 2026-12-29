package com.smartdocs.service.extraction;

import com.smartdocs.config.OcrProperties;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Real local Tesseract OCR provider supporting JPG, JPEG, PNG images and
 * scanned/image-only PDFs (rendered page-by-page using Apache PDFBox).
 *
 * <p>Activated by setting {@code OCR_PROVIDER=tesseract} ({@code app.ocr.provider=tesseract}).
 */
@Component
@ConditionalOnProperty(name = "app.ocr.provider", havingValue = "tesseract")
public class TesseractOcrProvider implements OcrProvider {

    private static final Logger log = LoggerFactory.getLogger(TesseractOcrProvider.class);

    private static final String PDF_CONTENT_TYPE = "application/pdf";
    private static final String PNG_CONTENT_TYPE = "image/png";
    private static final String JPEG_CONTENT_TYPE = "image/jpeg";
    private static final String JPG_CONTENT_TYPE = "image/jpg";

    private final OcrProperties ocrProperties;
    private final TesseractCommandRunner commandRunner;

    public TesseractOcrProvider(OcrProperties ocrProperties, TesseractCommandRunner commandRunner) {
        this.ocrProperties = ocrProperties;
        this.commandRunner = commandRunner;
    }

    @Override
    public boolean isConfigured() {
        String executable = ocrProperties.getTesseractPath();
        if (executable == null || executable.isBlank()) {
            return false;
        }
        String trimmed = executable.trim();
        if (trimmed.contains("/") || trimmed.contains("\\")) {
            Path path = Path.of(trimmed);
            return Files.isRegularFile(path) && Files.isExecutable(path);
        }
        return true;
    }

    @Override
    public String getProviderName() {
        return "tesseract";
    }

    @Override
    public OcrResult extractText(byte[] content, String contentType, String filename) {
        if (content == null || content.length == 0) {
            return new OcrResult(false, null, "No document content was provided for Tesseract OCR.");
        }

        if (!isConfigured()) {
            return new OcrResult(
                    false,
                    null,
                    "Tesseract executable was not found or is not executable at '"
                            + ocrProperties.getTesseractPath()
                            + "'. Install Tesseract OCR or configure TESSERACT_PATH."
            );
        }

        String language = ocrProperties.getLanguage();
        if (language == null || language.isBlank()) {
            return new OcrResult(
                    false,
                    null,
                    "Tesseract OCR language is not configured. Set TESSERACT_LANG (for example, 'eng')."
            );
        }

        String executablePath = ocrProperties.getTesseractPath().trim();
        String trimmedLanguage = language.trim();
        Duration timeout = Duration.ofSeconds(Math.max(1, ocrProperties.getTimeoutSeconds()));
        String normalizedType = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT).trim();

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("smartdocs-tesseract-");
            if (PDF_CONTENT_TYPE.equals(normalizedType)) {
                return extractFromPdf(content, tempDir, executablePath, trimmedLanguage, timeout, filename);
            }
            String imageExtension = resolveImageExtension(normalizedType, filename);
            if (imageExtension == null) {
                return new OcrResult(
                        false,
                        null,
                        "Unsupported content type for Tesseract OCR: '" + contentType + "'."
                );
            }
            return extractFromImage(content, imageExtension, tempDir, executablePath, trimmedLanguage, timeout);
        } catch (TesseractExecutionException ex) {
            log.warn("Tesseract OCR failed for '{}': {}", filename, ex.getMessage());
            return new OcrResult(false, null, ex.getMessage());
        } catch (IOException ex) {
            log.warn("Failed to prepare document '{}' for Tesseract OCR: {}", filename, ex.getMessage());
            return new OcrResult(
                    false,
                    null,
                    "Failed to prepare document for Tesseract OCR: " + ex.getMessage()
            );
        } finally {
            deleteDirectoryQuietly(tempDir);
        }
    }

    private OcrResult extractFromImage(
            byte[] content,
            String extension,
            Path tempDir,
            String executablePath,
            String language,
            Duration timeout
    ) throws IOException {
        Path imageFile = tempDir.resolve("input" + extension);
        Files.write(imageFile, content);

        String rawText = commandRunner.run(imageFile, executablePath, language, timeout);
        String trimmed = rawText == null ? "" : rawText.trim();
        if (trimmed.isEmpty()) {
            return new OcrResult(
                    false,
                    null,
                    "Tesseract OCR completed but did not detect any readable text."
            );
        }
        return new OcrResult(true, trimmed, null);
    }

    private OcrResult extractFromPdf(
            byte[] content,
            Path tempDir,
            String executablePath,
            String language,
            Duration timeout,
            String filename
    ) throws IOException {
        try (PDDocument document = Loader.loadPDF(content)) {
            int totalPages = document.getNumberOfPages();
            if (totalPages == 0) {
                return new OcrResult(false, null, "PDF contains no pages to process with Tesseract OCR.");
            }

            int maxPages = Math.max(1, ocrProperties.getMaxPdfPages());
            int pagesToProcess = Math.min(totalPages, maxPages);
            float renderDpi = Math.max(72, ocrProperties.getPdfRenderDpi());
            PDFRenderer renderer = new PDFRenderer(document);

            List<String> extractedPages = new ArrayList<>();
            for (int pageIndex = 0; pageIndex < pagesToProcess; pageIndex++) {
                int pageNumber = pageIndex + 1;
                Path pageFile = tempDir.resolve("page-" + pageNumber + ".png");
                try {
                    BufferedImage rendered = renderer.renderImageWithDPI(pageIndex, renderDpi, ImageType.RGB);
                    if (!ImageIO.write(rendered, "png", pageFile.toFile())) {
                        return new OcrResult(
                                false,
                                null,
                                "Failed to encode PDF page " + pageNumber + " as PNG for Tesseract OCR."
                        );
                    }

                    String pageText;
                    try {
                        pageText = commandRunner.run(pageFile, executablePath, language, timeout);
                    } catch (TesseractExecutionException ex) {
                        log.warn("Tesseract OCR failed on page {} of {} for '{}': {}",
                                pageNumber, totalPages, filename, ex.getMessage());
                        return new OcrResult(
                                false,
                                null,
                                "Tesseract OCR failed on page " + pageNumber + " of " + pagesToProcess
                                        + ": " + ex.getMessage()
                        );
                    }

                    String trimmedPage = pageText == null ? "" : pageText.trim();
                    if (!trimmedPage.isEmpty()) {
                        if (pagesToProcess > 1) {
                            extractedPages.add("--- Page " + pageNumber + " ---\n" + trimmedPage);
                        } else {
                            extractedPages.add(trimmedPage);
                        }
                    }
                } finally {
                    Files.deleteIfExists(pageFile);
                }
            }

            if (extractedPages.isEmpty()) {
                return new OcrResult(
                        false,
                        null,
                        "Tesseract OCR completed on " + pagesToProcess
                                + " PDF page(s) but did not detect any readable text."
                );
            }

            String combined = String.join("\n\n", extractedPages);
            String note = totalPages > pagesToProcess
                    ? "PDF has " + totalPages + " pages; Tesseract OCR processed the first "
                            + pagesToProcess + " pages (TESSERACT_MAX_PDF_PAGES limit)."
                    : null;

            return new OcrResult(true, combined, note);
        }
    }

    private String resolveImageExtension(String contentType, String filename) {
        if (PNG_CONTENT_TYPE.equals(contentType)) {
            return ".png";
        }
        if (JPEG_CONTENT_TYPE.equals(contentType) || JPG_CONTENT_TYPE.equals(contentType)) {
            return ".jpg";
        }
        if (filename != null) {
            String lower = filename.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".png")) {
                return ".png";
            }
            if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
                return ".jpg";
            }
        }
        return null;
    }

    private void deleteDirectoryQuietly(Path dir) {
        if (dir == null) {
            return;
        }
        try (var stream = Files.list(dir)) {
            for (Path entry : stream.toList()) {
                Files.deleteIfExists(entry);
            }
        } catch (IOException ignored) {
            // Best-effort cleanup
        }
        try {
            Files.deleteIfExists(dir);
        } catch (IOException ignored) {
            // Best-effort cleanup
        }
    }
}
