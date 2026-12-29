export type InvoiceReviewStatus = 'PENDING_REVIEW' | 'APPROVED' | 'REJECTED';

export type ExtractionSource = 'PDF_TEXT' | 'OCR' | 'MANUAL';

export type ExtractionStatus =
  | 'EXTRACTED'
  | 'PARTIAL'
  | 'OCR_REQUIRED'
  | 'AI_UNAVAILABLE';

export type ValidationSeverity = 'WARNING' | 'ERROR';

export interface InvoiceLineItemDto {
  id: string | null;
  lineOrder: number | null;
  description: string | null;
  quantity: number | null;
  unitPrice: number | null;
  lineTotal: number | null;
}

export interface InvoiceLineItemRequest {
  description: string | null;
  quantity: number | null;
  unitPrice: number | null;
  lineTotal: number | null;
}

export interface ValidationWarningDto {
  code: string;
  severity: ValidationSeverity;
  field: string;
  message: string;
  expectedValue: number | null;
  actualValue: number | null;
}

export interface DuplicateWarningDto {
  matchingInvoiceId: string;
  matchingVendorName: string | null;
  matchingInvoiceNumber: string | null;
  matchingInvoiceDate: string | null;
  matchingTotalAmount: number | null;
  matchingReviewStatus: InvoiceReviewStatus;
  matchingCreatedAt: string | null;
  message: string;
}

export interface InvoiceResponse {
  id: string;
  originalFilename: string;
  contentType: string;
  fileSizeBytes: number;
  extractionSource: ExtractionSource | null;
  extractionStatus: ExtractionStatus;
  extractionNote: string | null;
  vendorName: string | null;
  invoiceNumber: string | null;
  invoiceDate: string | null;
  dueDate: string | null;
  currency: string | null;
  subtotal: number | null;
  taxAmount: number | null;
  totalAmount: number | null;
  rawExtractedText: string | null;
  reviewStatus: InvoiceReviewStatus;
  reviewerNotes: string | null;
  lineItems: InvoiceLineItemDto[];
  validationWarnings: ValidationWarningDto[];
  possibleDuplicate: boolean;
  duplicateWarnings: DuplicateWarningDto[];
  createdAt: string;
  updatedAt: string;
}

export interface InvoiceSummaryResponse {
  id: string;
  originalFilename: string;
  contentType: string;
  extractionStatus: ExtractionStatus;
  vendorName: string | null;
  invoiceNumber: string | null;
  invoiceDate: string | null;
  dueDate: string | null;
  currency: string | null;
  subtotal: number | null;
  taxAmount: number | null;
  totalAmount: number | null;
  reviewStatus: InvoiceReviewStatus;
  possibleDuplicate: boolean;
  validationWarningCount: number;
  duplicateWarningCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface InvoiceUpdateRequest {
  vendorName: string | null;
  invoiceNumber: string | null;
  invoiceDate: string | null;
  dueDate: string | null;
  currency: string | null;
  subtotal: number | null;
  taxAmount: number | null;
  totalAmount: number | null;
  reviewStatus: InvoiceReviewStatus | null;
  reviewerNotes: string | null;
  lineItems: InvoiceLineItemRequest[] | null;
}

export interface ApiErrorResponse {
  status: number;
  error: string;
  message: string;
  timestamp: string;
  fieldErrors: Record<string, string>;
}
