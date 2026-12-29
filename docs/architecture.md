# SmartDocs Architecture

## Backend (`backend/smartdocs-backend`)

- **Runtime:** Java 17, Spring Boot 3.4.1, Maven
- **Dependencies:** Spring Web, Spring Data JPA, Spring Boot Validation, PostgreSQL Driver, Apache PDFBox 3.0.3, Spring Boot Test
- **Base package:** `com.smartdocs`

### Data Model

- `invoices` (`Invoice`): stores file metadata, extraction status/source/note, extracted/editable invoice fields, normalized duplicate-detection keys (`normalized_vendor_name`, `normalized_invoice_number`), raw extracted text, `review_status` (`PENDING_REVIEW`, `APPROVED`, `REJECTED`), `reviewer_notes`, duplicate flag metadata, and timestamps.
- `invoice_line_items` (`InvoiceLineItem`): `@ManyToOne` child rows ordered by `line_order` with description, quantity, unit price, line total, and timestamps.

### Processing Pipeline (`POST /api/invoices`)

1. **Upload Validation (`FileUploadValidator`)**: rejects empty, oversized, unsupported extensions (allowed: PDF, JPG, JPEG, PNG), mismatched MIME types, and invalid magic bytes. Sanitizes filename.
2. **Text Extraction (`DocumentTextExtractionService`)**:
   - PDFs: extracts selectable text via Apache PDFBox 3.0.3 (`Loader.loadPDF` + `PDFTextStripper`).
   - Image-only PDFs and images (JPG/JPEG/PNG): delegates to the `OcrProvider` interface.
     - Default (`OCR_PROVIDER=none`): `UnconfiguredOcrProvider` honestly reports `OCR_REQUIRED` without fabricating text.
     - Local OCR (`OCR_PROVIDER=tesseract`): `TesseractOcrProvider` renders scanned PDF pages via PDFBox `PDFRenderer` and runs the installed local Tesseract binary (`ProcessBuilderTesseractCommandRunner`) with file-based stdout/stderr redirection, per-page timeouts, page-order preservation, and guaranteed temp directory cleanup.
3. **AI Extraction (`InvoiceAiExtractor`)**:
   - Default (`AI_PROVIDER=none`): `UnconfiguredInvoiceAiExtractor` returns `available = false` (`AI_UNAVAILABLE`).
   - Native Gemini (`AI_PROVIDER=gemini`): `GeminiInvoiceAiExtractor` calls `POST https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent` with `x-goog-api-key` header from `GEMINI_API_KEY` (default model `gemini-3.5-flash-lite`), enforces strict JSON schema with `null` for missing/uncertain values, performs no automatic retries, and never falls back to another provider.
   - Configurable (`AI_PROVIDER=openai-compatible`): `OpenAiCompatibleInvoiceAiExtractor` calls `POST {AI_BASE_URL}/chat/completions` using `AI_API_KEY` and `AI_MODEL`. Both providers share `InvoiceExtractionJsonParser`.
4. **Duplicate Detection (`DuplicateDetectionService`)**: compares normalized vendor name + normalized invoice number against existing database records (excluding self ID on update). Flags `possibleDuplicate` and returns structured `DuplicateWarningDto` items; never auto-rejects or auto-approves.
5. **Deterministic Validation (`InvoiceValidationService`)**: checks required fields (`vendorName`, `invoiceNumber`, `invoiceDate`, `totalAmount`), due date vs invoice date, line item `quantity × unitPrice` vs `lineTotal`, sum of line items vs `subtotal`, and `subtotal + taxAmount` vs `totalAmount` using `BigDecimal` rounded `HALF_UP` to 2 decimal places.

### Connecting a Real OCR Provider

Implement `com.smartdocs.service.extraction.OcrProvider`, annotate it with `@ConditionalOnProperty(name = "app.ocr.provider", havingValue = "<your-provider>")`, and set `OCR_PROVIDER=<your-provider>` in the backend environment.

## Frontend (`frontend/smartdocs-frontend`)

- **Stack:** React 18, TypeScript, Vite, Tailwind CSS, React Router, Axios, Lucide React
- **Environment:** `VITE_API_BASE_URL` read via `src/config/env.ts`
- **Status:** Layout shell and placeholder pages ready to be wired to `/api/invoices`.
