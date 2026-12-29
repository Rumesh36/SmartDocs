package com.smartdocs.service.extraction;

import com.smartdocs.service.extraction.TesseractExecutionException.Reason;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Runs the installed local Tesseract executable using {@link ProcessBuilder}.
 * Redirects stdout and stderr to temporary files to avoid pipe-buffer deadlocks
 * and to keep diagnostic warnings out of the extracted OCR text.
 */
@Component
@ConditionalOnProperty(name = "app.ocr.provider", havingValue = "tesseract")
public class ProcessBuilderTesseractCommandRunner implements TesseractCommandRunner {

    private static final int MAX_STDERR_CHARS = 400;

    @Override
    public String run(Path imageFile, String executablePath, String language, Duration timeout) {
        Path outputDir = null;
        Process process = null;
        try {
            outputDir = Files.createTempDirectory("smartdocs-tess-io-");
            Path stdoutFile = outputDir.resolve("stdout.txt");
            Path stderrFile = outputDir.resolve("stderr.txt");

            ProcessBuilder processBuilder = new ProcessBuilder(
                    executablePath,
                    imageFile.toAbsolutePath().toString(),
                    "stdout",
                    "-l",
                    language
            );
            processBuilder.redirectOutput(stdoutFile.toFile());
            processBuilder.redirectError(stderrFile.toFile());

            process = processBuilder.start();

            long timeoutMillis = Math.max(1000L, timeout.toMillis());
            boolean finished = process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS);
            if (!finished) {
                destroyQuietly(process);
                throw new TesseractExecutionException(
                        Reason.TIMEOUT,
                        "Tesseract OCR timed out after " + timeout.toSeconds() + " seconds."
                );
            }

            int exitCode = process.exitValue();
            if (exitCode != 0) {
                String stderr = readTruncated(stderrFile);
                String detail = stderr.isEmpty() ? "" : ": " + stderr;
                throw new TesseractExecutionException(
                        Reason.FAILED,
                        "Tesseract OCR failed with exit code " + exitCode + detail
                );
            }

            return Files.readString(stdoutFile, StandardCharsets.UTF_8);
        } catch (TesseractExecutionException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            destroyQuietly(process);
            throw new TesseractExecutionException(
                    Reason.FAILED,
                    "Tesseract OCR execution was interrupted.",
                    ex
            );
        } catch (IOException ex) {
            throw new TesseractExecutionException(
                    Reason.NOT_AVAILABLE,
                    "Failed to execute Tesseract OCR at '" + executablePath + "': " + ex.getMessage(),
                    ex
            );
        } finally {
            deleteDirectoryQuietly(outputDir);
        }
    }

    private void destroyQuietly(Process process) {
        if (process == null) {
            return;
        }
        process.destroyForcibly();
        try {
            process.waitFor(2, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private String readTruncated(Path file) {
        if (file == null || !Files.exists(file)) {
            return "";
        }
        try {
            String content = Files.readString(file, StandardCharsets.UTF_8).trim();
            if (content.length() > MAX_STDERR_CHARS) {
                return content.substring(0, MAX_STDERR_CHARS) + "...";
            }
            return content;
        } catch (IOException ex) {
            return "";
        }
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
