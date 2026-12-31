# SmartDocs — AI-Assisted Invoice Extraction & Review

SmartDocs is a web application that helps an accounts clerk turn supplier invoices (PDFs and images) into structured, reviewable records. It is designed around a simple principle: **AI assists with extraction; application logic checks the data; a person remains responsible for the review decision.**

This project was built for the SmartDocs challenge. It is a working prototype, not an autonomous payment-approval system.

## 1. Problem understanding

Processing supplier invoices manually takes time and creates opportunities for transcription mistakes, missed fields and duplicate processing. The challenge is harder when invoices arrive in different layouts or as scanned documents rather than text-based PDFs.

The application therefore needs to do more than return text from a document. It should:
- accept common invoice document formats;
- extract useful invoice fields into a structured record;
- identify information that may need attention;
- help a clerk review and correct the extracted information; and
- avoid treating an AI response as proof that an invoice is correct or safe to pay.

## 2. What I built

### Frontend
- Dashboard with invoice metrics and recent records.
- Invoice list with status filtering.
- Upload page with drag-and-drop, file validation, progress and extraction warnings.
- Invoice detail and review page with editable invoice fields and line items, raw extracted text, reviewer notes and review decision controls.

### Backend
- Spring Boot REST API with PostgreSQL persistence using Spring Data JPA.
- PDF text extraction using Apache PDFBox.
- OCR provider abstraction with local Tesseract support for image-based documents.
- Configurable AI extraction, including native Google Gemini and an OpenAI-compatible provider.
- Deterministic financial validation and normalized duplicate detection.
- Centralized error handling and backend unit/slice tests.

## 3. How the system works

```mermaid
flowchart TD
    A[Clerk uploads PDF or image] --> B[Spring Boot API validates file]
    B --> C{Readable PDF text?}
    C -->|Yes| D[Extract text with PDFBox]
    C -->|No / image| E[OCR with Tesseract when enabled]
    D --> F[AI maps text to invoice fields]
    E --> F
    F --> G[Persist structured invoice in PostgreSQL]
    G --> H[Backend financial checks]
    G --> I[Duplicate check: normalized vendor + invoice number]
    H --> J[Warnings and review status]
    I --> J
    J --> K[Clerk reviews and corrects fields]
    K --> L[Clerk records review decision]
```

### Separation of responsibilities

| Component | Responsibility | What it does not guarantee |
| --- | --- | --- |
| PDFBox / Tesseract | Reads text from selectable PDFs or scanned/image documents | OCR can misread low-quality scans |
| AI extraction | Interprets extracted text and maps it to structured invoice fields | It does not prove the values are correct |
| Backend validation | Checks financial consistency and flags potential duplicates | A warning is not a legal or accounting determination |
| Human review | Lets the clerk inspect, correct and decide the review status | The prototype does not initiate a payment |

AI is used for interpreting document text, not for implementing every part of the application. File validation, persistence, duplicate matching, financial checks, API behaviour and review workflow are conventional application code.

## 4. Engineering decisions and challenges

### Supporting both text PDFs and scanned invoices
A selectable-text PDF can be read directly, but a scan is effectively an image. I used PDFBox for PDF text extraction and kept OCR behind a provider abstraction so scanned PDFs and image uploads can use Tesseract when it is enabled.

### Handling incomplete or uncertain AI output
Invoice layouts and scan quality vary. AI extraction can omit a field or misread a line-item value. The extraction request asks for strict JSON and uses null for missing or uncertain values rather than inventing them. The UI exposes the extracted information for human correction. AI errors, timeouts and malformed responses are handled as review cases; the integration does not silently switch to another provider or automatically retry.

### Keeping business checks deterministic
I kept financial validation and duplicate detection in the backend instead of asking the model to make those decisions. Duplicate matching uses normalized vendor and invoice-number information. Validation can flag inconsistencies for review, but it does not certify an invoice as payable.

### Connecting and deploying separate application layers
The frontend and Spring Boot API are deployed separately. This required configuring the frontend API base URL, backend CORS settings, database credentials and runtime environment variables without exposing server-side secrets in the browser.

### Making failure states visible
Unsupported files, unavailable OCR/AI providers and extraction failures should not look like successful extraction. The backend preserves an appropriate extraction state and gives the reviewer a path to inspect or complete the record manually.

## 5. Questions and assumptions

The challenge brief does not define a complete invoice schema or the council's approval policy. I made these prototype assumptions:

- The initial supported upload formats are PDF, JPG, JPEG and PNG.
- Invoice currency and date formats are taken from the document where available; the system should not guess a missing value.
- A duplicate warning is based on normalized vendor and invoice number. This is a useful signal, not a guarantee that two invoices are identical.
- Financial validation checks consistency of extracted amounts where the required values are available. It does not replace accounting policy or tax review.
- The clerk is the final decision-maker. The application does not transfer money or automatically approve payment.
- The prototype uses a configurable OCR/AI provider so extraction can be disabled or changed without making the application depend on one model.

Questions I would clarify with a real council team:
- Which invoice fields are mandatory for their workflow, and which supplier identifiers should be used for duplicate matching?
- What tolerance should be allowed for rounding and tax calculations?
- Which currencies, languages and document formats must be supported?
- What roles, audit history and approval permissions are required before production use?

## 6. Verification and known behaviour

I checked the backend build/test workflow and exercised the deployed application and invoice extraction flow. The backend health endpoint returned an UP response during deployment verification. During invoice extraction testing, I observed that line-item totals can sometimes be incomplete, which is why the review screen allows manual correction.

The following cases are the verification checklist I use to assess the workflow. The results should be recorded against the actual sample files used; this README does not claim that every possible invoice layout has passed.

| Case | Invoice scenario | Expected behaviour to check |
| --- | --- | --- |
| 1 | Text-based PDF with complete fields | PDFBox text extraction and structured field extraction |
| 2 | Scanned PDF | OCR path is used when Tesseract is enabled; unreadable values remain reviewable |
| 3 | JPG or PNG invoice | File is accepted and OCR is used when configured |
| 4 | Same vendor and invoice number uploaded again | Potential duplicate is flagged |
| 5 | Invoice with missing or unclear totals / line items | Missing values are not treated as certain; reviewer can correct the record |
| 6 | Invoice whose amounts do not reconcile | Backend validation surfaces a warning for review |

For a formal evaluation, each row should be paired with the actual test filename, observed result and any correction made. Do not interpret an expected behaviour in this table as a claim that every sample passed.

## 7. AI usage

AI is used at runtime to interpret invoice text and produce structured extraction output. It is not used as the source of truth for financial validation, duplicate detection or the clerk's final decision.

AI tools were also used as development assistance for selected explanations, debugging and implementation support. I reviewed and integrated the changes, made the application and architecture decisions, and tested the resulting workflows. The project still relies on standard Java, Spring Boot, SQL, React and TypeScript engineering rather than delegating the entire application to an AI model.

## 8. Known limitations and next steps

- Extraction quality depends on scan resolution, document layout, language and OCR quality.
- AI can miss or misread line-item fields; human review is still required.
- Duplicate matching based on vendor and invoice number can miss duplicates when those values are absent or inconsistent, and can flag records that need a closer look.
- The current validation rules are a prototype and would need to be agreed with the council's finance team.
- Production use would need stronger authentication and role-based permissions, a complete audit trail, monitoring, retention controls and broader testing against representative real invoices.
- Further work would include a larger verified invoice test set, more languages and layouts, and configurable council-specific validation rules.

## 9. Live demo

- **Frontend application:** https://smart-docs-549s.vercel.app/
- **Backend health endpoint:** https://smartdocs-3dpv.onrender.com/api/health
- **GitHub repository:** https://github.com/Rumesh36/SmartDocs
- **Screen recording:** [Add the shareable Google Drive demo link here]

The deployed frontend is the main entry point for reviewing the application.

## 10. Local setup

### Prerequisites
- Java 17
- Apache Maven 3.8+
- Node.js 18+ and npm
- PostgreSQL with a database named `smartdocs`

Create the database:

```sql
CREATE DATABASE smartdocs;
```

### Backend

From the repository root:

```bash
cd backend/smartdocs-backend
export DB_USERNAME=your_postgres_username
export DB_PASSWORD=your_postgres_password
mvn clean package
mvn spring-boot:run
```

See `backend/smartdocs-backend/.env.example` for the full configuration list.

### Frontend

```bash
cd frontend/smartdocs-frontend
npm install
```

Set `VITE_API_BASE_URL` in the frontend environment to the backend base URL, then run:

```bash
npm run dev
```

Open http://localhost:5173. Create a production build with `npm run build`.

## 11. Configuration reference

### Backend environment variables

| Variable | Required | Default | Description |
| --- | --- | --- | --- |
| `DB_USERNAME` | Yes | — | PostgreSQL username |
| `DB_PASSWORD` | Yes | — | PostgreSQL password |
| `SERVER_PORT` | No | `8080` | HTTP server port |
| `CORS_ALLOWED_ORIGINS` | No | `http://localhost:5173` | Comma-separated allowed origins for `/api/**` |
| `UPLOAD_MAX_FILE_SIZE_BYTES` | No | `10485760` | Maximum upload size (10 MB) |
| `OCR_PROVIDER` | No | `none` | `none` or `tesseract` |
| `TESSERACT_PATH` | No | `/usr/bin/tesseract` | Tesseract executable path |
| `TESSERACT_LANG` | No | `eng` | Tesseract language code(s) |
| `TESSERACT_TIMEOUT_SECONDS` | No | `30` | Per-image/page OCR timeout |
| `TESSERACT_PDF_DPI` | No | `300` | DPI for rendering scanned PDF pages |
| `TESSERACT_MAX_PDF_PAGES` | No | `20` | Maximum scanned PDF pages processed per upload |
| `AI_PROVIDER` | No | `none` | `none`, `gemini` or `openai-compatible` |
| `GEMINI_API_KEY` | When Gemini is selected | — | Google Gemini key; backend environment only |
| `GEMINI_MODEL` | No | `gemini-3.5-flash-lite` | Gemini model ID |
| `GEMINI_BASE_URL` | No | `https://generativelanguage.googleapis.com/v1beta` | Native Gemini API base URL |
| `GEMINI_TIMEOUT_SECONDS` | No | `30` | Gemini request timeout |
| `AI_API_KEY` | When OpenAI-compatible is selected | — | Provider key; backend environment only |
| `AI_BASE_URL` | No | `https://api.openai.com/v1` | OpenAI-compatible API base URL |
| `AI_MODEL` | No | `gpt-4o-mini` | OpenAI-compatible model name |
| `AI_TIMEOUT_SECONDS` | No | `30` | AI request timeout |

**Important configuration behaviour:** With `OCR_PROVIDER=none`, image uploads and scanned PDFs are saved with `extractionStatus: "OCR_REQUIRED"`; the application does not fabricate text. Set `OCR_PROVIDER=tesseract` to enable local OCR for JPG, JPEG, PNG and scanned PDFs. Without an AI provider, extracted text can still be saved with `extractionStatus: "AI_UNAVAILABLE"` for manual completion.

### Native Google Gemini extraction

Keep the API key in the backend environment only. Do not commit it or expose it through frontend variables.

```bash
export AI_PROVIDER=gemini
export GEMINI_API_KEY=your_gemini_api_key
export GEMINI_MODEL=gemini-3.5-flash-lite
mvn spring-boot:run
```

The integration calls the native Gemini `generateContent` endpoint, requests JSON output and uses null for missing or uncertain values. It does not perform automatic retries or silently fall back to another provider. Rate limits, authentication errors, timeouts and malformed responses are handled as cases requiring review.

### Tesseract OCR

On Ubuntu / Debian:

```bash
sudo apt-get update
sudo apt-get install -y tesseract-ocr tesseract-ocr-eng
tesseract --version
tesseract --list-langs
```

Enable it for the backend:

```bash
export OCR_PROVIDER=tesseract
export TESSERACT_PATH=/usr/bin/tesseract
export TESSERACT_LANG=eng
mvn spring-boot:run
```

Selectable-text PDFs use PDFBox directly (`PDF_TEXT`). Tesseract is used for images and PDFs without sufficient selectable text.

## 12. Backend API

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/api/health` | Service health check |
| `POST` | `/api/invoices` | Upload PDF/JPG/JPEG/PNG using multipart part `file`; extract, validate, flag duplicates and save for review |
| `GET` | `/api/invoices` | List invoice summaries; optional `?status=PENDING_REVIEW`, `APPROVED` or `REJECTED` |
| `GET` | `/api/invoices/{id}` | Retrieve invoice details, line items and warnings |
| `PUT` | `/api/invoices/{id}` | Save manual corrections, line items, reviewer notes and review status; validation and duplicate detection run again |

---

**Project status:** challenge prototype. Extracted values must be reviewed; the application does not provide an autonomous payment approval or payment execution service.
