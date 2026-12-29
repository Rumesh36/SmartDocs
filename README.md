# SmartDocs

SmartDocs is an AI-powered Invoice Extraction and Verification System built incrementally.

## Current Status

- **Backend (`backend/smartdocs-backend`):** Core invoice workflow implemented (PostgreSQL JPA entities & repositories, upload validation, PDFBox text extraction, OCR provider abstraction, configurable OpenAI-compatible AI extraction, deterministic financial validation, normalized duplicate detection, REST API, centralized error handling, and unit/slice tests).
- **Frontend (`frontend/smartdocs-frontend`):** Complete invoice management UI connected to the backend API (Dashboard with live metrics and recent invoices, Invoice Listing with status filtering, Upload page with drag-and-drop/validation/progress/result warnings, and Invoice Detail & Review page with editable fields, line items, raw text viewer, and human review decision controls).

## Environment Variables

### Backend

Set these environment variables before starting the Spring Boot server (see `backend/smartdocs-backend/.env.example`):

| Variable | Required | Default | Description |
| --- | --- | --- | --- |
| `DB_USERNAME` | Yes | — | PostgreSQL username |
| `DB_PASSWORD` | Yes | — | PostgreSQL password |
| `SERVER_PORT` | No | `8080` | HTTP server port |
| `CORS_ALLOWED_ORIGINS` | No | `http://localhost:5173` | Comma-separated allowed origins for `/api/**` |
| `UPLOAD_MAX_FILE_SIZE_BYTES` | No | `10485760` | Maximum upload size in bytes (10 MB) |
| `OCR_PROVIDER` | No | `none` | OCR provider: `none` or `tesseract` (local Tesseract OCR) |
| `TESSERACT_PATH` | No | `/usr/bin/tesseract` | Path to local Tesseract executable |
| `TESSERACT_LANG` | No | `eng` | Tesseract language code(s), e.g., `eng` |
| `TESSERACT_TIMEOUT_SECONDS` | No | `30` | Per-image/page OCR timeout in seconds |
| `TESSERACT_PDF_DPI` | No | `300` | DPI used when rendering scanned PDF pages via PDFBox |
| `TESSERACT_MAX_PDF_PAGES` | No | `20` | Maximum scanned PDF pages processed per upload |
| `AI_PROVIDER` | No | `none` | AI extractor provider: `none`, `gemini`, or `openai-compatible` |
| `GEMINI_API_KEY` | When `AI_PROVIDER=gemini` | — | Google Gemini API key (backend env only; never commit or expose to frontend) |
| `GEMINI_MODEL` | No | `gemini-3.5-flash-lite` | Gemini model ID used with `generateContent` |
| `GEMINI_BASE_URL` | No | `https://generativelanguage.googleapis.com/v1beta` | Native Gemini Developer API base URL |
| `GEMINI_TIMEOUT_SECONDS` | No | `30` | Connect/read timeout for Gemini requests (no automatic retries) |
| `AI_API_KEY` | When `AI_PROVIDER=openai-compatible` | — | API key for OpenAI-compatible provider (backend env only) |
| `AI_BASE_URL` | No | `https://api.openai.com/v1` | Base URL for any OpenAI-compatible API |
| `AI_MODEL` | No | `gpt-4o-mini` | Model name for OpenAI-compatible extraction |
| `AI_TIMEOUT_SECONDS` | No | `30` | Connect/read timeout for AI requests |

> **Important:** With `OCR_PROVIDER=none` (default), image uploads and scanned (image-only) PDFs are saved with `extractionStatus: "OCR_REQUIRED"` and are never fabricated. Set `OCR_PROVIDER=tesseract` to enable real local Tesseract OCR for JPG, JPEG, PNG, and scanned PDFs. Without an AI provider configured, extracted text (PDFBox or OCR) is still saved with `extractionStatus: "AI_UNAVAILABLE"` so a human reviewer can populate/verify fields manually.

### Enabling Native Google Gemini Extraction (Free Tier)

Store your key only in the backend shell environment (never in source code, `.env` committed to Git, or frontend variables):

```bash
export AI_PROVIDER=gemini
export GEMINI_API_KEY=your_gemini_api_key
export GEMINI_MODEL=gemini-3.5-flash-lite   # default
mvn spring-boot:run
```

SmartDocs calls `POST https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent` with the `x-goog-api-key` header, requests strict JSON output with `null` for missing or uncertain values, performs **no automatic retries**, and **never falls back** to another provider. Rate limits (`429`), authentication failures (`401`/`403`), unavailable models (`404`), timeouts, and malformed JSON are saved safely for manual review.

### Installing & Enabling Local Tesseract OCR

On Ubuntu / Debian:

```bash
sudo apt-get update
sudo apt-get install -y tesseract-ocr tesseract-ocr-eng
tesseract --version
tesseract --list-langs
```

Run the backend with Tesseract OCR enabled:

```bash
export OCR_PROVIDER=tesseract
export TESSERACT_PATH=/usr/bin/tesseract
export TESSERACT_LANG=eng
mvn spring-boot:run
```

Selectable-text PDFs continue to use Apache PDFBox directly (`PDF_TEXT`); Tesseract is only invoked for JPG/JPEG/PNG images and PDFs without sufficient selectable text.

### Frontend

The frontend reads the backend base URL strictly from `VITE_API_BASE_URL` (see `frontend/smartdocs-frontend/.env.example` and `.env.development`). Never place database credentials or AI API keys in frontend code.

## Backend API Endpoints

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/api/health` | Service health check |
| `POST` | `/api/invoices` | Upload a PDF, JPG, JPEG, or PNG (`multipart/form-data`, part name `file`), extract, validate, flag duplicates, save as `PENDING_REVIEW` |
| `GET` | `/api/invoices` | List invoice summaries (optional `?status=PENDING_REVIEW\|APPROVED\|REJECTED`) |
| `GET` | `/api/invoices/{id}` | Retrieve full invoice details, line items, validation warnings, and duplicate warnings |
| `PUT` | `/api/invoices/{id}` | Save manual corrections, line items, reviewer notes, and review status; re-runs validation and duplicate detection |

## Prerequisites

- **Java 17** (`java -version`)
- **Apache Maven 3.8+** (`mvn -version`)
- **Node.js 18+** and **npm** (`node -v`, `npm -v`)
- **PostgreSQL** with database `smartdocs`:
  ```sql
  CREATE DATABASE smartdocs;
  ```

## Building & Running

### Backend (`backend/smartdocs-backend`)

Build and run tests:

```bash
cd backend/smartdocs-backend
mvn clean package
```

Run the backend:

```bash
export DB_USERNAME=your_postgres_username
export DB_PASSWORD=your_postgres_password
# Optional: enable AI extraction
export AI_PROVIDER=openai-compatible
export AI_API_KEY=your_api_key
mvn spring-boot:run
```

### Frontend (`frontend/smartdocs-frontend`)

```bash
cd frontend/smartdocs-frontend
npm install
npm run dev
```

Open `http://localhost:5173`. Production build: `npm run build`.
