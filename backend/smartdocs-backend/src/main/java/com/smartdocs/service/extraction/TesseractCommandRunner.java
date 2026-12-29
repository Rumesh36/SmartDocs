package com.smartdocs.service.extraction;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Executes the local Tesseract binary against a single image file.
 * Separated to keep process handling isolated and unit-testable.
 */
public interface TesseractCommandRunner {

    String run(Path imageFile, String executablePath, String language, Duration timeout);
}
