package com.smartdocs.validation;

import com.smartdocs.config.UploadProperties;
import com.smartdocs.exception.InvalidDocumentException;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class FileUploadValidator {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "jpg", "jpeg", "png");
    private static final Map<String, Set<String>> ALLOWED_MIME_TYPES_BY_EXT = Map.of(
            "pdf", Set.of("application/pdf"),
            "jpg", Set.of("image/jpeg", "image/jpg"),
            "jpeg", Set.of("image/jpeg", "image/jpg"),
            "png", Set.of("image/png")
    );

    private final UploadProperties uploadProperties;

    public FileUploadValidator(UploadProperties uploadProperties) {
        this.uploadProperties = uploadProperties;
    }

    public ValidatedUpload validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidDocumentException("Uploaded file must not be empty.");
        }

        long maxBytes = uploadProperties.getMaxFileSizeBytes();
        if (file.getSize() > maxBytes) {
            throw new InvalidDocumentException(
                    "Uploaded file exceeds the maximum allowed size of " + maxBytes + " bytes."
            );
        }

        String sanitizedFilename = sanitizeFilename(file.getOriginalFilename());
        String extension = extractExtension(sanitizedFilename);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new InvalidDocumentException(
                    "Unsupported file type '." + extension + "'. Allowed types: PDF, JPG, JPEG, PNG."
            );
        }

        String declaredContentType = file.getContentType() == null
                ? ""
                : file.getContentType().toLowerCase(Locale.ROOT).trim();
        Set<String> allowedMimes = ALLOWED_MIME_TYPES_BY_EXT.get(extension);
        if (!declaredContentType.isEmpty() && !allowedMimes.contains(declaredContentType)) {
            throw new InvalidDocumentException(
                    "Content type '" + declaredContentType + "' does not match file extension '." + extension + "'."
            );
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new InvalidDocumentException("Unable to read uploaded file contents.", ex);
        }

        if (content.length == 0) {
            throw new InvalidDocumentException("Uploaded file must not be empty.");
        }
        if (content.length > maxBytes) {
            throw new InvalidDocumentException(
                    "Uploaded file exceeds the maximum allowed size of " + maxBytes + " bytes."
            );
        }

        if (!matchesMagicBytes(extension, content)) {
            throw new InvalidDocumentException(
                    "File content does not match the declared format (" + extension.toUpperCase(Locale.ROOT) + ")."
            );
        }

        String canonicalContentType = switch (extension) {
            case "pdf" -> "application/pdf";
            case "png" -> "image/png";
            default -> "image/jpeg";
        };

        return new ValidatedUpload(sanitizedFilename, canonicalContentType, content.length, content);
    }

    private String sanitizeFilename(String rawFilename) {
        if (rawFilename == null || rawFilename.isBlank()) {
            throw new InvalidDocumentException("Uploaded file must include a filename.");
        }
        String normalized = rawFilename.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        String trimmed = baseName.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidDocumentException("Uploaded file must include a valid filename.");
        }
        return trimmed.length() > 255 ? trimmed.substring(trimmed.length() - 255) : trimmed;
    }

    private String extractExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        if (lastDot < 0 || lastDot == filename.length() - 1) {
            throw new InvalidDocumentException(
                    "Uploaded file must have an extension. Allowed types: PDF, JPG, JPEG, PNG."
            );
        }
        return filename.substring(lastDot + 1).toLowerCase(Locale.ROOT);
    }

    private boolean matchesMagicBytes(String extension, byte[] content) {
        return switch (extension) {
            case "pdf" -> content.length >= 4
                    && content[0] == 0x25 // %
                    && content[1] == 0x50 // P
                    && content[2] == 0x44 // D
                    && content[3] == 0x46; // F
            case "png" -> content.length >= 4
                    && (content[0] & 0xFF) == 0x89
                    && content[1] == 0x50 // P
                    && content[2] == 0x4E // N
                    && content[3] == 0x47; // G
            case "jpg", "jpeg" -> content.length >= 3
                    && (content[0] & 0xFF) == 0xFF
                    && (content[1] & 0xFF) == 0xD8
                    && (content[2] & 0xFF) == 0xFF;
            default -> false;
        };
    }

    public record ValidatedUpload(
            String filename,
            String contentType,
            long fileSizeBytes,
            byte[] content
    ) {
    }
}
