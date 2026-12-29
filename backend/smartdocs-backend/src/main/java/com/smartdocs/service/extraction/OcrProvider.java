package com.smartdocs.service.extraction;

/**
 * Abstraction for OCR / vision text extraction on scanned (image-only) PDFs
 * and image uploads (JPG, JPEG, PNG).
 *
 * <p>Implementations can integrate providers such as Tesseract, AWS Textract,
 * Azure Document Intelligence, or Google Document AI and be activated via
 * {@code app.ocr.provider}.
 */
public interface OcrProvider {

    boolean isConfigured();

    String getProviderName();

    OcrResult extractText(byte[] content, String contentType, String filename);
}
