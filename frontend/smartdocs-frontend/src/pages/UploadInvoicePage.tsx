import {
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  FileText,
  FileUp,
  Loader2,
  RotateCcw,
  ShieldCheck,
  X,
} from 'lucide-react';
import { type DragEvent, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertBanner } from '../components/invoices/AlertBanner';
import {
  DuplicateFlagBadge,
  ExtractionStatusBadge,
  ReviewStatusBadge,
} from '../components/invoices/StatusBadges';
import { WarningsPanel } from '../components/invoices/WarningsPanel';
import { uploadInvoice } from '../services/invoiceService';
import type { InvoiceResponse } from '../types/invoice';
import { extractApiError } from '../utils/apiError';
import { formatCurrency, formatDate, formatFileSize } from '../utils/formatters';

const ALLOWED_EXTENSIONS = new Set(['pdf', 'jpg', 'jpeg', 'png']);
const ALLOWED_MIME_TYPES = new Set([
  'application/pdf',
  'image/jpeg',
  'image/jpg',
  'image/png',
]);
const MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024; // 10 MB

const pipelineSteps = [
  {
    step: '01',
    title: 'Upload & Validation',
    description: 'Checks file extension, MIME type, magic bytes, and size (max 10 MB).',
  },
  {
    step: '02',
    title: 'Text Extraction',
    description: 'Uses PDFBox for selectable PDFs; delegates scans/images to OCR provider.',
  },
  {
    step: '03',
    title: 'Structured Extraction',
    description: 'Calls configured AI backend provider (returns null when uncertain).',
  },
  {
    step: '04',
    title: 'Checks & Human Review',
    description: 'Runs arithmetic checks and duplicate detection; never auto-approves.',
  },
];

function validateClientFile(file: File): string | null {
  if (file.size === 0) {
    return 'The selected file is empty.';
  }
  if (file.size > MAX_FILE_SIZE_BYTES) {
    return `File exceeds the maximum allowed size of ${formatFileSize(MAX_FILE_SIZE_BYTES)}.`;
  }
  const parts = file.name.split('.');
  const extension = parts.length > 1 ? parts[parts.length - 1].toLowerCase() : '';
  if (!ALLOWED_EXTENSIONS.has(extension)) {
    return 'Unsupported file type. Please choose a PDF, JPG, JPEG, or PNG file.';
  }
  if (file.type && !ALLOWED_MIME_TYPES.has(file.type.toLowerCase())) {
    return `Unsupported content type (${file.type}). Allowed: PDF, JPG, JPEG, PNG.`;
  }
  return null;
}

export function UploadInvoicePage() {
  const inputRef = useRef<HTMLInputElement | null>(null);
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [isDragging, setIsDragging] = useState(false);
  const [validationError, setValidationError] = useState<string | null>(null);
  const [uploadError, setUploadError] = useState<{
    message: string;
    fieldErrors?: Record<string, string>;
  } | null>(null);
  const [uploading, setUploading] = useState(false);
  const [progress, setProgress] = useState(0);
  const [result, setResult] = useState<InvoiceResponse | null>(null);

  const handleFileSelection = (file: File | null) => {
    setUploadError(null);
    setResult(null);
    if (!file) {
      setSelectedFile(null);
      setValidationError(null);
      return;
    }

    const error = validateClientFile(file);
    if (error) {
      setSelectedFile(null);
      setValidationError(error);
      return;
    }

    setValidationError(null);
    setSelectedFile(file);
  };

  const handleDrop = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    event.stopPropagation();
    setIsDragging(false);
    if (uploading) {
      return;
    }
    const file = event.dataTransfer.files?.[0] ?? null;
    handleFileSelection(file);
  };

  const handleDragOver = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    event.stopPropagation();
    if (!uploading) {
      setIsDragging(true);
    }
  };

  const handleDragLeave = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    event.stopPropagation();
    setIsDragging(false);
  };

  const handleUpload = async () => {
    if (!selectedFile || uploading) {
      return;
    }

    setUploading(true);
    setProgress(0);
    setUploadError(null);
    setResult(null);

    try {
      const response = await uploadInvoice(selectedFile, (percent) => {
        setProgress(percent);
      });
      setResult(response);
      setSelectedFile(null);
      if (inputRef.current) {
        inputRef.current.value = '';
      }
    } catch (err) {
      const parsed = extractApiError(err, 'Failed to upload invoice.');
      setUploadError({
        message: parsed.message,
        fieldErrors: parsed.fieldErrors,
      });
    } finally {
      setUploading(false);
    }
  };

  const handleReset = () => {
    setSelectedFile(null);
    setValidationError(null);
    setUploadError(null);
    setResult(null);
    setProgress(0);
    if (inputRef.current) {
      inputRef.current.value = '';
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <Link
          to="/invoices"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 transition-colors hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to Invoices
        </Link>
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <div className="space-y-5 lg:col-span-2">
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-base font-semibold text-slate-900">
              Upload Invoice Document
            </h2>
            <p className="mt-1 text-sm text-slate-500">
              Accepted formats: PDF, JPG, JPEG, and PNG (up to 10 MB). Uploaded documents
              are saved as <span className="font-medium text-slate-700">Pending Review</span>.
            </p>

            {validationError && (
              <div className="mt-4">
                <AlertBanner
                  variant="error"
                  title="Invalid file"
                  message={validationError}
                  onDismiss={() => setValidationError(null)}
                />
              </div>
            )}

            {uploadError && (
              <div className="mt-4">
                <AlertBanner
                  variant="error"
                  title="Upload failed"
                  message={uploadError.message}
                  fieldErrors={uploadError.fieldErrors}
                  onDismiss={() => setUploadError(null)}
                />
              </div>
            )}

            {!result && (
              <>
                <div
                  onDrop={handleDrop}
                  onDragOver={handleDragOver}
                  onDragLeave={handleDragLeave}
                  className={[
                    'mt-5 flex flex-col items-center justify-center rounded-xl border-2 border-dashed px-6 py-12 text-center transition-colors',
                    isDragging
                      ? 'border-indigo-500 bg-indigo-50/50'
                      : 'border-slate-300 bg-slate-50/70 hover:border-slate-400',
                  ].join(' ')}
                >
                  <input
                    ref={inputRef}
                    type="file"
                    accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
                    className="hidden"
                    onChange={(event) => {
                      const file = event.target.files?.[0] ?? null;
                      handleFileSelection(file);
                    }}
                  />

                  <div className="flex h-12 w-12 items-center justify-center rounded-xl border border-slate-200 bg-white text-slate-500 shadow-sm">
                    <FileUp className="h-6 w-6" strokeWidth={1.7} />
                  </div>
                  <p className="mt-4 text-sm font-medium text-slate-900">
                    Drag and drop your invoice here
                  </p>
                  <p className="mt-1 text-xs text-slate-500">
                    PDF, JPG, JPEG, or PNG · Maximum file size 10 MB
                  </p>
                  <button
                    type="button"
                    disabled={uploading}
                    onClick={() => inputRef.current?.click()}
                    className="mt-5 inline-flex items-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 shadow-sm transition-colors hover:bg-slate-50 disabled:opacity-60"
                  >
                    Browse files
                  </button>
                </div>

                {selectedFile && (
                  <div className="mt-4 rounded-xl border border-slate-200 bg-slate-50/60 p-4">
                    <div className="flex items-start justify-between gap-3">
                      <div className="flex min-w-0 items-center gap-3">
                        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-slate-200 bg-white text-indigo-600">
                          <FileText className="h-5 w-5" />
                        </div>
                        <div className="min-w-0">
                          <p className="truncate text-sm font-medium text-slate-900">
                            {selectedFile.name}
                          </p>
                          <p className="text-xs text-slate-500">
                            {formatFileSize(selectedFile.size)}
                            {selectedFile.type ? ` · ${selectedFile.type}` : ''}
                          </p>
                        </div>
                      </div>
                      {!uploading && (
                        <button
                          type="button"
                          onClick={() => handleFileSelection(null)}
                          className="rounded-md p-1 text-slate-400 hover:bg-slate-200/70 hover:text-slate-600"
                          aria-label="Remove selected file"
                        >
                          <X className="h-4 w-4" />
                        </button>
                      )}
                    </div>

                    {uploading && (
                      <div className="mt-4">
                        <div className="flex items-center justify-between text-xs text-slate-600">
                          <span className="inline-flex items-center gap-1.5 font-medium">
                            <Loader2 className="h-3.5 w-3.5 animate-spin text-indigo-600" />
                            {progress < 100
                              ? 'Uploading document...'
                              : 'Extracting text and running checks...'}
                          </span>
                          <span className="tabular-nums">{progress}%</span>
                        </div>
                        <div className="mt-2 h-2 w-full overflow-hidden rounded-full bg-slate-200">
                          <div
                            className="h-full rounded-full bg-indigo-600 transition-all duration-150"
                            style={{ width: `${progress}%` }}
                          />
                        </div>
                      </div>
                    )}

                    <div className="mt-4 flex flex-wrap items-center justify-end gap-2.5">
                      <button
                        type="button"
                        disabled={uploading}
                        onClick={handleReset}
                        className="rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-60"
                      >
                        Cancel
                      </button>
                      <button
                        type="button"
                        disabled={uploading}
                        onClick={handleUpload}
                        className="inline-flex items-center gap-2 rounded-lg bg-slate-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800 disabled:opacity-60"
                      >
                        {uploading && <Loader2 className="h-4 w-4 animate-spin" />}
                        {uploading ? 'Processing...' : 'Upload & Process'}
                      </button>
                    </div>
                  </div>
                )}
              </>
            )}
          </section>

          {result && (
            <section className="space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <div className="flex flex-col gap-3 border-b border-slate-100 pb-4 sm:flex-row sm:items-start sm:justify-between">
                <div className="flex items-start gap-3">
                  <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-emerald-50 text-emerald-600">
                    <CheckCircle2 className="h-5 w-5" />
                  </div>
                  <div>
                    <h3 className="text-sm font-semibold text-slate-900">
                      Invoice Uploaded &amp; Saved
                    </h3>
                    <p className="mt-0.5 text-xs text-slate-500">
                      {result.originalFilename} · {formatFileSize(result.fileSizeBytes)}
                      {result.extractionSource ? ` · Source: ${result.extractionSource}` : ''}
                    </p>
                  </div>
                </div>
                <div className="flex flex-wrap items-center gap-1.5">
                  <ExtractionStatusBadge status={result.extractionStatus} />
                  <ReviewStatusBadge status={result.reviewStatus} />
                  {result.possibleDuplicate && (
                    <DuplicateFlagBadge count={result.duplicateWarnings.length} />
                  )}
                </div>
              </div>

              <div className="grid grid-cols-2 gap-4 sm:grid-cols-4">
                <div>
                  <p className="text-xs text-slate-500">Vendor</p>
                  <p className="mt-0.5 truncate text-sm font-medium text-slate-900">
                    {result.vendorName ?? '—'}
                  </p>
                </div>
                <div>
                  <p className="text-xs text-slate-500">Invoice #</p>
                  <p className="mt-0.5 truncate text-sm font-medium text-slate-900">
                    {result.invoiceNumber ?? '—'}
                  </p>
                </div>
                <div>
                  <p className="text-xs text-slate-500">Invoice Date</p>
                  <p className="mt-0.5 text-sm font-medium text-slate-900">
                    {formatDate(result.invoiceDate)}
                  </p>
                </div>
                <div>
                  <p className="text-xs text-slate-500">Total Amount</p>
                  <p className="mt-0.5 text-sm font-semibold tabular-nums text-slate-900">
                    {formatCurrency(result.totalAmount, result.currency)}
                  </p>
                </div>
              </div>

              <WarningsPanel
                extractionNote={result.extractionNote}
                validationWarnings={result.validationWarnings}
                duplicateWarnings={result.duplicateWarnings}
                showSuccessWhenEmpty
              />

              <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-4">
                <button
                  type="button"
                  onClick={handleReset}
                  className="inline-flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
                >
                  <RotateCcw className="h-4 w-4" />
                  Upload Another
                </button>
                <div className="flex flex-wrap items-center gap-2.5">
                  <Link
                    to="/invoices"
                    className="rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
                  >
                    View All Invoices
                  </Link>
                  <Link
                    to={`/invoices/${result.id}`}
                    className="inline-flex items-center gap-2 rounded-lg bg-slate-900 px-4 py-2 text-sm font-medium text-white hover:bg-slate-800"
                  >
                    Review &amp; Edit Invoice
                    <ArrowRight className="h-4 w-4" />
                  </Link>
                </div>
              </div>
            </section>
          )}
        </div>

        <aside className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm self-start">
          <div className="flex items-center gap-2 text-slate-900">
            <ShieldCheck className="h-4 w-4 text-indigo-600" />
            <h3 className="text-sm font-semibold">Processing Pipeline</h3>
          </div>
          <ol className="mt-4 space-y-4">
            {pipelineSteps.map(({ step, title, description }) => (
              <li key={step} className="flex gap-3">
                <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-md bg-slate-100 text-[11px] font-semibold tabular-nums text-slate-600">
                  {step}
                </span>
                <div>
                  <p className="text-sm font-medium text-slate-800">{title}</p>
                  <p className="mt-0.5 text-xs leading-relaxed text-slate-500">
                    {description}
                  </p>
                </div>
              </li>
            ))}
          </ol>
        </aside>
      </div>
    </div>
  );
}
