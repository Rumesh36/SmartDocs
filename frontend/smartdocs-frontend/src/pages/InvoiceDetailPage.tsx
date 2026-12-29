import {
  ArrowLeft,
  ChevronDown,
  ChevronUp,
  FileText,
  Loader2,
  Plus,
  RefreshCw,
  Save,
  ShieldCheck,
  Trash2,
} from 'lucide-react';
import { type FormEvent, useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { AlertBanner } from '../components/invoices/AlertBanner';
import {
  DuplicateFlagBadge,
  ExtractionStatusBadge,
  ReviewStatusBadge,
} from '../components/invoices/StatusBadges';
import { WarningsPanel } from '../components/invoices/WarningsPanel';
import { getInvoice, updateInvoice } from '../services/invoiceService';
import type {
  InvoiceResponse,
  InvoiceReviewStatus,
  InvoiceUpdateRequest,
} from '../types/invoice';
import { extractApiError } from '../utils/apiError';
import {
  formatDateTime,
  formatFileSize,
  toNullableNumber,
  toNullableString,
} from '../utils/formatters';

interface EditableLineItem {
  key: string;
  description: string;
  quantity: string;
  unitPrice: string;
  lineTotal: string;
}

interface InvoiceFormState {
  vendorName: string;
  invoiceNumber: string;
  invoiceDate: string;
  dueDate: string;
  currency: string;
  subtotal: string;
  taxAmount: string;
  totalAmount: string;
  reviewStatus: InvoiceReviewStatus;
  reviewerNotes: string;
  lineItems: EditableLineItem[];
}

const reviewDecisionOptions: {
  value: InvoiceReviewStatus;
  label: string;
  description: string;
  activeClass: string;
}[] = [
  {
    value: 'PENDING_REVIEW',
    label: 'Pending Review',
    description: 'Keep open for further verification.',
    activeClass: 'border-amber-400 bg-amber-50/70 text-amber-900',
  },
  {
    value: 'APPROVED',
    label: 'Approved',
    description: 'Confirm extracted data is verified.',
    activeClass: 'border-emerald-500 bg-emerald-50/70 text-emerald-900',
  },
  {
    value: 'REJECTED',
    label: 'Rejected',
    description: 'Decline invoice (e.g., invalid or duplicate).',
    activeClass: 'border-rose-500 bg-rose-50/70 text-rose-900',
  },
];

let lineItemCounter = 0;

function createLineItemKey(): string {
  lineItemCounter += 1;
  return `line-${lineItemCounter}`;
}

function toFormState(invoice: InvoiceResponse): InvoiceFormState {
  return {
    vendorName: invoice.vendorName ?? '',
    invoiceNumber: invoice.invoiceNumber ?? '',
    invoiceDate: invoice.invoiceDate ?? '',
    dueDate: invoice.dueDate ?? '',
    currency: invoice.currency ?? '',
    subtotal: invoice.subtotal !== null ? String(invoice.subtotal) : '',
    taxAmount: invoice.taxAmount !== null ? String(invoice.taxAmount) : '',
    totalAmount: invoice.totalAmount !== null ? String(invoice.totalAmount) : '',
    reviewStatus: invoice.reviewStatus,
    reviewerNotes: invoice.reviewerNotes ?? '',
    lineItems: invoice.lineItems.map((item) => ({
      key: item.id ?? createLineItemKey(),
      description: item.description ?? '',
      quantity: item.quantity !== null ? String(item.quantity) : '',
      unitPrice: item.unitPrice !== null ? String(item.unitPrice) : '',
      lineTotal: item.lineTotal !== null ? String(item.lineTotal) : '',
    })),
  };
}

function toUpdatePayload(form: InvoiceFormState): InvoiceUpdateRequest {
  return {
    vendorName: toNullableString(form.vendorName),
    invoiceNumber: toNullableString(form.invoiceNumber),
    invoiceDate: toNullableString(form.invoiceDate),
    dueDate: toNullableString(form.dueDate),
    currency: toNullableString(form.currency),
    subtotal: toNullableNumber(form.subtotal),
    taxAmount: toNullableNumber(form.taxAmount),
    totalAmount: toNullableNumber(form.totalAmount),
    reviewStatus: form.reviewStatus,
    reviewerNotes: toNullableString(form.reviewerNotes),
    lineItems: form.lineItems.map((item) => ({
      description: toNullableString(item.description),
      quantity: toNullableNumber(item.quantity),
      unitPrice: toNullableNumber(item.unitPrice),
      lineTotal: toNullableNumber(item.lineTotal),
    })),
  };
}

export function InvoiceDetailPage() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();

  const [invoice, setInvoice] = useState<InvoiceResponse | null>(null);
  const [form, setForm] = useState<InvoiceFormState | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<{ message: string; status?: number } | null>(
    null
  );
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState<{
    message: string;
    fieldErrors?: Record<string, string>;
  } | null>(null);
  const [saveSuccess, setSaveSuccess] = useState<string | null>(null);
  const [showRawText, setShowRawText] = useState(false);
  const [isDirty, setIsDirty] = useState(false);

  const loadInvoice = useCallback(
    (invoiceId: string, signal?: AbortSignal) => {
      setLoading(true);
      setLoadError(null);
      setSaveError(null);
      setSaveSuccess(null);

      getInvoice(invoiceId, signal)
        .then((data) => {
          setInvoice(data);
          setForm(toFormState(data));
          setIsDirty(false);
        })
        .catch((err) => {
          if (signal?.aborted) {
            return;
          }
          const parsed = extractApiError(err, 'Failed to load invoice details.');
          setLoadError({ message: parsed.message, status: parsed.status });
        })
        .finally(() => {
          if (!signal?.aborted) {
            setLoading(false);
          }
        });
    },
    []
  );

  useEffect(() => {
    if (!id) {
      setLoading(false);
      setLoadError({ message: 'Invoice ID is missing.', status: 400 });
      return;
    }
    const controller = new AbortController();
    loadInvoice(id, controller.signal);
    return () => controller.abort();
  }, [id, loadInvoice]);

  const updateField = <K extends keyof InvoiceFormState>(
    field: K,
    value: InvoiceFormState[K]
  ) => {
    setForm((prev) => (prev ? { ...prev, [field]: value } : prev));
    setIsDirty(true);
    setSaveSuccess(null);
  };

  const updateLineItem = (
    key: string,
    field: Exclude<keyof EditableLineItem, 'key'>,
    value: string
  ) => {
    setForm((prev) => {
      if (!prev) return prev;
      return {
        ...prev,
        lineItems: prev.lineItems.map((item) =>
          item.key === key ? { ...item, [field]: value } : item
        ),
      };
    });
    setIsDirty(true);
    setSaveSuccess(null);
  };

  const addLineItem = () => {
    setForm((prev) => {
      if (!prev) return prev;
      return {
        ...prev,
        lineItems: [
          ...prev.lineItems,
          {
            key: createLineItemKey(),
            description: '',
            quantity: '',
            unitPrice: '',
            lineTotal: '',
          },
        ],
      };
    });
    setIsDirty(true);
    setSaveSuccess(null);
  };

  const removeLineItem = (key: string) => {
    setForm((prev) => {
      if (!prev) return prev;
      return {
        ...prev,
        lineItems: prev.lineItems.filter((item) => item.key !== key),
      };
    });
    setIsDirty(true);
    setSaveSuccess(null);
  };

  const handleSubmit = async (event: FormEvent) => {
  event.preventDefault();

  if (!id || !form || saving) {
    return;
  }

  setSaving(true);
  setSaveError(null);
  setSaveSuccess(null);

  try {
    const updated = await updateInvoice(id, toUpdatePayload(form));

    setInvoice(updated);
    setForm(toFormState(updated));
    setIsDirty(false);

    setSaveSuccess(
      'Invoice changes and review status saved successfully.'
    );

    // Navigate back to the invoice list after successful save.
    navigate('/invoices');
  } catch (err) {
    const parsed = extractApiError(
      err,
      'Failed to save invoice changes.'
    );

    setSaveError({
      message: parsed.message,
      fieldErrors: parsed.fieldErrors,
    });
  } finally {
    setSaving(false);
  }
};

  if (loading) {
    return (
      <div className="space-y-4">
        <div className="h-6 w-32 animate-pulse rounded bg-slate-200" />
        <div className="h-28 animate-pulse rounded-xl bg-white border border-slate-200" />
        <div className="h-96 animate-pulse rounded-xl bg-white border border-slate-200" />
      </div>
    );
  }

  if (loadError || !invoice || !form) {
    return (
      <div className="space-y-4">
        <Link
          to="/invoices"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to Invoices
        </Link>
        <AlertBanner
          variant="error"
          title={loadError?.status === 404 ? 'Invoice not found' : 'Unable to load invoice'}
          message={loadError?.message ?? 'Invoice data could not be retrieved.'}
        />
        {id && loadError?.status !== 404 && (
          <button
            type="button"
            onClick={() => loadInvoice(id)}
            className="inline-flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            <RefreshCw className="h-4 w-4" />
            Retry
          </button>
        )}
      </div>
    );
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link
          to="/invoices"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to Invoices
        </Link>
        <div className="flex items-center gap-2">
          {isDirty && (
            <span className="rounded-full bg-amber-100 px-2.5 py-0.5 text-xs font-medium text-amber-800">
              Unsaved changes
            </span>
          )}
          <button
            type="button"
            onClick={() => id && loadInvoice(id)}
            disabled={saving}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-60"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Reload
          </button>
        </div>
      </div>

      {/* Document metadata header */}
      <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
        <div className="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
          <div className="flex min-w-0 items-start gap-3">
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-slate-600">
              <FileText className="h-5 w-5" />
            </div>
            <div className="min-w-0">
              <h2 className="truncate text-base font-semibold text-slate-900">
                {invoice.vendorName ?? invoice.originalFilename}
              </h2>
              <p className="mt-0.5 text-xs text-slate-500">
                {invoice.originalFilename} · {formatFileSize(invoice.fileSizeBytes)} ·{' '}
                {invoice.contentType}
                {invoice.extractionSource ? ` · Source: ${invoice.extractionSource}` : ''}
              </p>
              <p className="mt-1 text-[11px] text-slate-400">
                Uploaded {formatDateTime(invoice.createdAt)} · Last updated{' '}
                {formatDateTime(invoice.updatedAt)}
              </p>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <ExtractionStatusBadge status={invoice.extractionStatus} />
            <ReviewStatusBadge status={invoice.reviewStatus} />
            {invoice.possibleDuplicate && (
              <DuplicateFlagBadge count={invoice.duplicateWarnings.length} />
            )}
          </div>
        </div>
      </section>

      {saveSuccess && (
        <AlertBanner
          variant="success"
          message={saveSuccess}
          onDismiss={() => setSaveSuccess(null)}
        />
      )}

      {saveError && (
        <AlertBanner
          variant="error"
          title="Could not save changes"
          message={saveError.message}
          fieldErrors={saveError.fieldErrors}
          onDismiss={() => setSaveError(null)}
        />
      )}

      <WarningsPanel
        extractionNote={invoice.extractionNote}
        validationWarnings={invoice.validationWarnings}
        duplicateWarnings={invoice.duplicateWarnings}
        showSuccessWhenEmpty
      />

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-3">
        {/* Editable invoice details & line items */}
        <div className="space-y-5 xl:col-span-2">
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h3 className="text-sm font-semibold text-slate-900">Invoice Details</h3>
            <p className="mt-0.5 text-xs text-slate-500">
              Review and correct extracted fields. Leave unknown values blank rather than
              guessing.
            </p>

            <div className="mt-5 grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <label
                  htmlFor="vendorName"
                  className="block text-xs font-medium text-slate-700"
                >
                  Vendor Name
                </label>
                <input
                  id="vendorName"
                  type="text"
                  maxLength={255}
                  value={form.vendorName}
                  onChange={(e) => updateField('vendorName', e.target.value)}
                  placeholder="Enter vendor name"
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>

              <div>
                <label
                  htmlFor="invoiceNumber"
                  className="block text-xs font-medium text-slate-700"
                >
                  Invoice Number
                </label>
                <input
                  id="invoiceNumber"
                  type="text"
                  maxLength={100}
                  value={form.invoiceNumber}
                  onChange={(e) => updateField('invoiceNumber', e.target.value)}
                  placeholder="e.g. INV-2026-001"
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>

              <div>
                <label
                  htmlFor="currency"
                  className="block text-xs font-medium text-slate-700"
                >
                  Currency (ISO Code)
                </label>
                <input
                  id="currency"
                  type="text"
                  maxLength={10}
                  value={form.currency}
                  onChange={(e) => updateField('currency', e.target.value)}
                  placeholder="e.g. USD"
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm uppercase text-slate-900 shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>

              <div>
                <label
                  htmlFor="invoiceDate"
                  className="block text-xs font-medium text-slate-700"
                >
                  Invoice Date
                </label>
                <input
                  id="invoiceDate"
                  type="date"
                  value={form.invoiceDate}
                  onChange={(e) => updateField('invoiceDate', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>

              <div>
                <label
                  htmlFor="dueDate"
                  className="block text-xs font-medium text-slate-700"
                >
                  Due Date
                </label>
                <input
                  id="dueDate"
                  type="date"
                  value={form.dueDate}
                  onChange={(e) => updateField('dueDate', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>

              <div>
                <label
                  htmlFor="subtotal"
                  className="block text-xs font-medium text-slate-700"
                >
                  Subtotal
                </label>
                <input
                  id="subtotal"
                  type="number"
                  step="any"
                  value={form.subtotal}
                  onChange={(e) => updateField('subtotal', e.target.value)}
                  placeholder="0.00"
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm tabular-nums text-slate-900 shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>

              <div>
                <label
                  htmlFor="taxAmount"
                  className="block text-xs font-medium text-slate-700"
                >
                  Tax Amount
                </label>
                <input
                  id="taxAmount"
                  type="number"
                  step="any"
                  value={form.taxAmount}
                  onChange={(e) => updateField('taxAmount', e.target.value)}
                  placeholder="0.00"
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm tabular-nums text-slate-900 shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>

              <div className="sm:col-span-2">
                <label
                  htmlFor="totalAmount"
                  className="block text-xs font-medium text-slate-700"
                >
                  Total Amount
                </label>
                <input
                  id="totalAmount"
                  type="number"
                  step="any"
                  value={form.totalAmount}
                  onChange={(e) => updateField('totalAmount', e.target.value)}
                  placeholder="0.00"
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm font-semibold tabular-nums text-slate-900 shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>
            </div>
          </section>

          {/* Line items editor */}
          <section className="rounded-xl border border-slate-200 bg-white shadow-sm overflow-hidden">
            <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4">
              <div>
                <h3 className="text-sm font-semibold text-slate-900">
                  Line Items ({form.lineItems.length})
                </h3>
                <p className="text-xs text-slate-500">
                  Quantity × unit price and sum of line totals are checked on save.
                </p>
              </div>
              <button
                type="button"
                onClick={addLineItem}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50"
              >
                <Plus className="h-3.5 w-3.5" />
                Add Item
              </button>
            </div>

            {form.lineItems.length === 0 ? (
              <div className="px-6 py-10 text-center text-xs text-slate-500">
                No line items recorded. Click <span className="font-medium">Add Item</span>{' '}
                to add one manually.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                  <thead className="bg-slate-50">
                    <tr>
                      <th className="min-w-[200px] px-4 py-2.5 font-semibold uppercase tracking-wider text-slate-500">
                        Description
                      </th>
                      <th className="w-24 px-3 py-2.5 font-semibold uppercase tracking-wider text-slate-500">
                        Qty
                      </th>
                      <th className="w-28 px-3 py-2.5 font-semibold uppercase tracking-wider text-slate-500">
                        Unit Price
                      </th>
                      <th className="w-28 px-3 py-2.5 font-semibold uppercase tracking-wider text-slate-500">
                        Line Total
                      </th>
                      <th className="w-12 px-3 py-2.5 text-right font-semibold uppercase tracking-wider text-slate-500">
                        <span className="sr-only">Remove</span>
                      </th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {form.lineItems.map((item) => {
                      const qty = toNullableNumber(item.quantity);
                      const unit = toNullableNumber(item.unitPrice);
                      const calcHint =
                        qty !== null && unit !== null ? (qty * unit).toFixed(2) : null;

                      return (
                        <tr key={item.key} className="align-top">
                          <td className="px-4 py-3">
                            <input
                              type="text"
                              maxLength={1000}
                              value={item.description}
                              onChange={(e) =>
                                updateLineItem(item.key, 'description', e.target.value)
                              }
                              placeholder="Item description"
                              className="w-full rounded-md border border-slate-300 px-2.5 py-1.5 text-sm text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                            />
                          </td>
                          <td className="px-3 py-3">
                            <input
                              type="number"
                              step="any"
                              value={item.quantity}
                              onChange={(e) =>
                                updateLineItem(item.key, 'quantity', e.target.value)
                              }
                              placeholder="0"
                              className="w-full rounded-md border border-slate-300 px-2.5 py-1.5 text-sm tabular-nums text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                            />
                          </td>
                          <td className="px-3 py-3">
                            <input
                              type="number"
                              step="any"
                              value={item.unitPrice}
                              onChange={(e) =>
                                updateLineItem(item.key, 'unitPrice', e.target.value)
                              }
                              placeholder="0.00"
                              className="w-full rounded-md border border-slate-300 px-2.5 py-1.5 text-sm tabular-nums text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                            />
                          </td>
                          <td className="px-3 py-3">
                            <input
                              type="number"
                              step="any"
                              value={item.lineTotal}
                              onChange={(e) =>
                                updateLineItem(item.key, 'lineTotal', e.target.value)
                              }
                              placeholder="0.00"
                              className="w-full rounded-md border border-slate-300 px-2.5 py-1.5 text-sm tabular-nums text-slate-900 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                            />
                            {calcHint !== null && (
                              <p className="mt-1 text-[10px] tabular-nums text-slate-400">
                                Calc: {calcHint}
                              </p>
                            )}
                          </td>
                          <td className="px-3 py-3 text-right">
                            <button
                              type="button"
                              onClick={() => removeLineItem(item.key)}
                              className="mt-1 rounded-md p-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600"
                              aria-label="Remove line item"
                            >
                              <Trash2 className="h-4 w-4" />
                            </button>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {/* Raw extracted text viewer */}
          {invoice.rawExtractedText && (
            <section className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
              <button
                type="button"
                onClick={() => setShowRawText((prev) => !prev)}
                className="flex w-full items-center justify-between px-6 py-4 text-left hover:bg-slate-50/70"
              >
                <div>
                  <h3 className="text-sm font-semibold text-slate-900">
                    Raw Extracted Text
                  </h3>
                  <p className="text-xs text-slate-500">
                    Source text extracted from the document ({invoice.extractionSource}).
                  </p>
                </div>
                {showRawText ? (
                  <ChevronUp className="h-4 w-4 text-slate-400" />
                ) : (
                  <ChevronDown className="h-4 w-4 text-slate-400" />
                )}
              </button>
              {showRawText && (
                <div className="border-t border-slate-100 bg-slate-50 p-5">
                  <pre className="max-h-96 overflow-auto whitespace-pre-wrap break-words font-mono text-xs leading-relaxed text-slate-700">
                    {invoice.rawExtractedText}
                  </pre>
                </div>
              )}
            </section>
          )}
        </div>

        {/* Sticky human review decision panel */}
        <aside className="self-start xl:sticky xl:top-20">
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <div className="flex items-center gap-2 text-slate-900">
              <ShieldCheck className="h-4 w-4 text-indigo-600" />
              <h3 className="text-sm font-semibold">Human Review Decision</h3>
            </div>
            <p className="mt-1 text-xs leading-relaxed text-slate-500">
              Invoices are never automatically approved. Record your decision after
              checking extracted fields and any warnings.
            </p>

            <fieldset className="mt-4 space-y-2">
              <legend className="sr-only">Review status</legend>
              {reviewDecisionOptions.map((option) => {
                const selected = form.reviewStatus === option.value;
                return (
                  <label
                    key={option.value}
                    className={[
                      'flex cursor-pointer items-start gap-2.5 rounded-lg border p-3 transition-colors',
                      selected
                        ? option.activeClass
                        : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50',
                    ].join(' ')}
                  >
                    <input
                      type="radio"
                      name="reviewStatus"
                      value={option.value}
                      checked={selected}
                      onChange={() => updateField('reviewStatus', option.value)}
                      className="mt-0.5 h-4 w-4 accent-slate-900"
                    />
                    <div className="text-xs">
                      <span className="block font-semibold">{option.label}</span>
                      <span className="mt-0.5 block opacity-80">{option.description}</span>
                    </div>
                  </label>
                );
              })}
            </fieldset>

            <div className="mt-4">
              <label
                htmlFor="reviewerNotes"
                className="block text-xs font-medium text-slate-700"
              >
                Reviewer Notes
              </label>
              <textarea
                id="reviewerNotes"
                rows={4}
                maxLength={2000}
                value={form.reviewerNotes}
                onChange={(e) => updateField('reviewerNotes', e.target.value)}
                placeholder="Document any corrections, duplicate checks, or approval reasoning..."
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 shadow-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
              />
              <p className="mt-1 text-right text-[11px] text-slate-400">
                {form.reviewerNotes.length}/2000
              </p>
            </div>

            <button
              type="submit"
              disabled={saving}
              className="mt-4 inline-flex w-full items-center justify-center gap-2 rounded-lg bg-slate-900 px-4 py-2.5 text-sm font-medium text-white shadow-sm transition-colors hover:bg-slate-800 disabled:opacity-60"
            >
              {saving ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                <Save className="h-4 w-4" />
              )}
              {saving ? 'Saving...' : 'Save Changes'}
            </button>
          </section>
        </aside>
      </div>
    </form>
  );
}
