package com.smartdocs.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smartdocs.config.UploadProperties;
import com.smartdocs.exception.InvalidDocumentException;
import com.smartdocs.validation.FileUploadValidator.ValidatedUpload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class FileUploadValidatorTest {

    private FileUploadValidator validator;

    @BeforeEach
    void setUp() {
        UploadProperties properties = new UploadProperties();
        properties.setMaxFileSizeBytes(1024);
        validator = new FileUploadValidator(properties);
    }

    @Test
    void acceptsValidPdfPngAndJpegFiles() {
        MockMultipartFile pdf = new MockMultipartFile(
                "file", "invoice.pdf", "application/pdf", "%PDF-1.4 sample".getBytes());
        MockMultipartFile png = new MockMultipartFile(
                "file", "scan.PNG", "image/png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D});
        MockMultipartFile jpg = new MockMultipartFile(
                "file", "photo.jpg", "image/jpg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});

        ValidatedUpload pdfResult = validator.validate(pdf);
        assertThat(pdfResult.contentType()).isEqualTo("application/pdf");

        ValidatedUpload pngResult = validator.validate(png);
        assertThat(pngResult.contentType()).isEqualTo("image/png");

        ValidatedUpload jpgResult = validator.validate(jpg);
        assertThat(jpgResult.contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void rejectsEmptyUnsupportedOversizedAndSpoofedFiles() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0]);
        assertThatThrownBy(() -> validator.validate(empty))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("empty");

        MockMultipartFile unsupported = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());
        assertThatThrownBy(() -> validator.validate(unsupported))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("Unsupported");

        MockMultipartFile oversized = new MockMultipartFile(
                "file", "big.pdf", "application/pdf", new byte[2048]);
        assertThatThrownBy(() -> validator.validate(oversized))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("maximum allowed size");

        MockMultipartFile spoofed = new MockMultipartFile(
                "file", "fake.pdf", "application/pdf", "not actually a pdf".getBytes());
        assertThatThrownBy(() -> validator.validate(spoofed))
                .isInstanceOf(InvalidDocumentException.class)
                .hasMessageContaining("does not match");
    }

    @Test
    void sanitizesPathTraversalInFilename() {
        MockMultipartFile pdf = new MockMultipartFile(
                "file", "../../etc/invoice.pdf", "application/pdf", "%PDF-1.4".getBytes());

        ValidatedUpload result = validator.validate(pdf);

        assertThat(result.filename()).isEqualTo("invoice.pdf");
    }
}
