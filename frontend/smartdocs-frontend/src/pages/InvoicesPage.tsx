import {
  AlertTriangle,
  ArrowRight,
  FileText,
  RefreshCw,
  Trash2,
  Upload,
} from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { AlertBanner } from '../components/invoices/AlertBanner';
import {
  DuplicateFlagBadge,
  ExtractionStatusBadge,
  ReviewStatusBadge,
} from '../components/invoices/StatusBadges';
import {
  deleteInvoice,
  listInvoices,
} from '../services/invoiceService';
import type {
  InvoiceReviewStatus,
  InvoiceSummaryResponse,
} from '../types/invoice';
import { extractApiError } from '../utils/apiError';
import { formatCurrency, formatDate } from '../utils/formatters';

type StatusFilter = 'ALL' | InvoiceReviewStatus;

const filterOptions: { value: StatusFilter; label: string }[] = [
  { value: 'ALL', label: 'All' },
  { value: 'PENDING_REVIEW', label: 'Pending Review' },
  { value: 'APPROVED', label: 'Approved' },
  { value: 'REJECTED', label: 'Rejected' },
];

function parseStatusParam(value: string | null): StatusFilter {
  if (
    value === 'PENDING_REVIEW' ||
    value === 'APPROVED' ||
    value === 'REJECTED'
  ) {
    return value;
  }
  return 'ALL';
}

export function InvoicesPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const activeFilter = parseStatusParam(searchParams.get('status'));

  const [invoices, setInvoices] = useState<InvoiceSummaryResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);

  const loadInvoices = useCallback(
    (filter: StatusFilter, signal?: AbortSignal) => {
      setLoading(true);
      setError(null);

      const statusParam = filter === 'ALL' ? undefined : filter;

      listInvoices(statusParam, signal)
        .then((data) => {
          setInvoices(data);
        })
        .catch((err) => {
          if (signal?.aborted) {
            return;
          }

          setError(extractApiError(err, 'Failed to load invoices.').message);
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
    const controller = new AbortController();

    loadInvoices(activeFilter, controller.signal);

    return () => controller.abort();
  }, [activeFilter, loadInvoices]);

  const handleFilterChange = (filter: StatusFilter) => {
    if (filter === 'ALL') {
      setSearchParams({});
    } else {
      setSearchParams({ status: filter });
    }
  };

  const handleDeleteInvoice = async (
    id: string,
    filename: string
  ) => {
    if (deletingId) {
      return;
    }

    const confirmed = window.confirm(
      `Are you sure you want to permanently delete "${filename}"?\n\nThis will also delete its associated invoice line items. This action cannot be undone.`
    );

    if (!confirmed) {
      return;
    }

    setDeletingId(id);
    setError(null);

    try {
      await deleteInvoice(id);

      setInvoices((currentInvoices) =>
        currentInvoices.filter((invoice) => invoice.id !== id)
      );
    } catch (err) {
      setError(
        extractApiError(err, 'Failed to delete invoice.').message
      );
    } finally {
      setDeletingId(null);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div
          className="inline-flex flex-wrap gap-1 rounded-xl border border-slate-200 bg-white p-1 shadow-sm"
          role="tablist"
          aria-label="Filter invoices by review status"
        >
          {filterOptions.map(({ value, label }) => {
            const selected = activeFilter === value;

            return (
              <button
                key={value}
                type="button"
                role="tab"
                aria-selected={selected}
                onClick={() => handleFilterChange(value)}
                className={[
                  'rounded-lg px-3 py-1.5 text-xs font-medium transition-colors',
                  selected
                    ? 'bg-slate-900 text-white shadow-sm'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
                ].join(' ')}
              >
                {label}
              </button>
            );
          })}
        </div>

        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={() => loadInvoices(activeFilter)}
            disabled={loading || deletingId !== null}
            className="inline-flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50 disabled:opacity-60"
          >
            <RefreshCw
              className={[
                'h-4 w-4',
                loading ? 'animate-spin' : '',
              ].join(' ')}
            />
            <span className="hidden sm:inline">Refresh</span>
          </button>

          <Link
            to="/upload"
            className="inline-flex items-center justify-center gap-2 rounded-lg bg-slate-900 px-3.5 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800"
          >
            <Upload className="h-4 w-4" />
            Upload Invoice
          </Link>
        </div>
      </div>

      {error && (
        <AlertBanner
          variant="error"
          title="Invoice operation failed"
          message={error}
        />
      )}

      <section className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
        {loading ? (
          <div className="space-y-3 p-5">
            {[0, 1, 2, 3, 4].map((row) => (
              <div
                key={row}
                className="h-12 animate-pulse rounded-lg bg-slate-100"
              />
            ))}
          </div>
        ) : error && invoices.length === 0 ? (
          <div className="px-6 py-14 text-center">
            <p className="text-sm font-semibold text-slate-800">
              Could not retrieve invoice list.
            </p>
            <button
              type="button"
              onClick={() => loadInvoices(activeFilter)}
              className="mt-3 inline-flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              Retry
            </button>
          </div>
        ) : invoices.length === 0 ? (
          <div className="px-6 py-16 text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-slate-100 text-slate-400">
              <FileText className="h-6 w-6" strokeWidth={1.7} />
            </div>

            <h2 className="mt-4 text-sm font-semibold text-slate-900">
              {activeFilter === 'ALL'
                ? 'No invoices found'
                : `No invoices with status "${filterOptions.find((o) => o.value === activeFilter)?.label}"`}
            </h2>

            <p className="mx-auto mt-1 max-w-md text-sm text-slate-500">
              {activeFilter === 'ALL'
                ? 'Upload a PDF, JPG, JPEG, or PNG invoice to start extraction, validation, and human review.'
                : 'Try selecting another status filter or upload a new invoice.'}
            </p>

            {activeFilter === 'ALL' ? (
              <Link
                to="/upload"
                className="mt-5 inline-flex items-center gap-2 rounded-lg bg-slate-900 px-3.5 py-2 text-sm font-medium text-white hover:bg-slate-800"
              >
                <Upload className="h-4 w-4" />
                Upload Invoice
              </Link>
            ) : (
              <button
                type="button"
                onClick={() => handleFilterChange('ALL')}
                className="mt-5 inline-flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Show all invoices
              </button>
            )}
          </div>
        ) : (
          <>
            {/* Desktop / tablet table */}
            <div className="hidden overflow-x-auto md:block">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50">
                  <tr>
                    <th className="px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Vendor &amp; File
                    </th>
                    <th className="whitespace-nowrap px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Invoice #
                    </th>
                    <th className="whitespace-nowrap px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Date
                    </th>
                    <th className="whitespace-nowrap px-5 py-3 text-right text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Amount
                    </th>
                    <th className="whitespace-nowrap px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Extraction
                    </th>
                    <th className="whitespace-nowrap px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Review Status
                    </th>
                    <th className="whitespace-nowrap px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Flags
                    </th>
                    <th className="whitespace-nowrap px-5 py-3 text-right text-xs font-semibold uppercase tracking-wider text-slate-500">
                      Actions
                    </th>
                  </tr>
                </thead>

                <tbody className="divide-y divide-slate-100 bg-white">
                  {invoices.map((invoice) => (
                    <tr
                      key={invoice.id}
                      className="transition-colors hover:bg-slate-50/70"
                    >
                      <td className="px-5 py-3.5">
                        <div className="max-w-[240px]">
                          <p className="truncate font-medium text-slate-900">
                            {invoice.vendorName ?? (
                              <span className="font-normal italic text-slate-400">
                                Missing vendor
                              </span>
                            )}
                          </p>
                          <p className="truncate text-xs text-slate-500">
                            {invoice.originalFilename}
                          </p>
                        </div>
                      </td>

                      <td className="whitespace-nowrap px-5 py-3.5 text-slate-700">
                        {invoice.invoiceNumber ?? '—'}
                      </td>

                      <td className="whitespace-nowrap px-5 py-3.5 text-slate-600">
                        {formatDate(invoice.invoiceDate)}
                      </td>

                      <td className="whitespace-nowrap px-5 py-3.5 text-right font-medium tabular-nums text-slate-900">
                        {formatCurrency(invoice.totalAmount, invoice.currency)}
                      </td>

                      <td className="whitespace-nowrap px-5 py-3.5">
                        <ExtractionStatusBadge status={invoice.extractionStatus} />
                      </td>

                      <td className="whitespace-nowrap px-5 py-3.5">
                        <ReviewStatusBadge status={invoice.reviewStatus} />
                      </td>

                      <td className="whitespace-nowrap px-5 py-3.5">
                        <div className="flex flex-wrap items-center gap-1.5">
                          {invoice.possibleDuplicate && (
                            <DuplicateFlagBadge count={invoice.duplicateWarningCount} />
                          )}

                          {invoice.validationWarningCount > 0 && (
                            <span className="inline-flex items-center gap-1 rounded-full border border-amber-200 bg-amber-50 px-2 py-0.5 text-xs font-medium text-amber-800">
                              <AlertTriangle className="h-3 w-3" />
                              {invoice.validationWarningCount}
                            </span>
                          )}

                          {!invoice.possibleDuplicate &&
                            invoice.validationWarningCount === 0 && (
                              <span className="text-xs text-slate-400">—</span>
                            )}
                        </div>
                      </td>

                      <td className="whitespace-nowrap px-5 py-3.5 text-right">
                        <div className="flex items-center justify-end gap-2">
                          <Link
                            to={`/invoices/${invoice.id}`}
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 transition-colors hover:border-indigo-200 hover:text-indigo-600"
                          >
                            Review
                            <ArrowRight className="h-3.5 w-3.5" />
                          </Link>

                          <button
                            type="button"
                            title="Delete invoice"
                            aria-label={`Delete ${invoice.originalFilename}`}
                            disabled={deletingId !== null}
                            onClick={() =>
                              handleDeleteInvoice(
                                invoice.id,
                                invoice.originalFilename
                              )
                            }
                            className="inline-flex items-center justify-center rounded-lg border border-red-200 bg-white p-1.5 text-red-600 transition-colors hover:bg-red-50 disabled:cursor-not-allowed disabled:opacity-50"
                          >
                            {deletingId === invoice.id ? (
                              <RefreshCw className="h-4 w-4 animate-spin" />
                            ) : (
                              <Trash2 className="h-4 w-4" />
                            )}
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            {/* Mobile card layout */}
            <ul className="divide-y divide-slate-100 md:hidden">
              {invoices.map((invoice) => (
                <li key={invoice.id} className="p-4">
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="truncate text-sm font-semibold text-slate-900">
                        {invoice.vendorName ?? (
                          <span className="font-normal italic text-slate-400">
                            Missing vendor
                          </span>
                        )}
                      </p>

                      <p className="mt-0.5 truncate text-xs text-slate-500">
                        {invoice.invoiceNumber ?? 'No #'} ·{' '}
                        {formatDate(invoice.invoiceDate)}
                      </p>
                    </div>

                    <p className="shrink-0 text-sm font-semibold tabular-nums text-slate-900">
                      {formatCurrency(invoice.totalAmount, invoice.currency)}
                    </p>
                  </div>

                  <div className="mt-3 flex flex-wrap items-center gap-1.5">
                    <ReviewStatusBadge status={invoice.reviewStatus} />
                    <ExtractionStatusBadge status={invoice.extractionStatus} />

                    {invoice.possibleDuplicate && (
                      <DuplicateFlagBadge count={invoice.duplicateWarningCount} />
                    )}

                    {invoice.validationWarningCount > 0 && (
                      <span className="inline-flex items-center gap-1 rounded-full border border-amber-200 bg-amber-50 px-2 py-0.5 text-xs font-medium text-amber-800">
                        <AlertTriangle className="h-3 w-3" />
                        {invoice.validationWarningCount}
                      </span>
                    )}
                  </div>

                  <div className="mt-3 flex items-center justify-between gap-3 border-t border-slate-100 pt-2.5">
                    <span className="truncate text-[11px] text-slate-400">
                      {invoice.originalFilename}
                    </span>

                    <div className="flex shrink-0 items-center gap-3">
                      <Link
                        to={`/invoices/${invoice.id}`}
                        className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600"
                      >
                        Open review
                        <ArrowRight className="h-3.5 w-3.5" />
                      </Link>

                      <button
                        type="button"
                        title="Delete invoice"
                        aria-label={`Delete ${invoice.originalFilename}`}
                        disabled={deletingId !== null}
                        onClick={() =>
                          handleDeleteInvoice(
                            invoice.id,
                            invoice.originalFilename
                          )
                        }
                        className="inline-flex items-center justify-center rounded-lg border border-red-200 p-1.5 text-red-600 hover:bg-red-50 disabled:cursor-not-allowed disabled:opacity-50"
                      >
                        {deletingId === invoice.id ? (
                          <RefreshCw className="h-4 w-4 animate-spin" />
                        ) : (
                          <Trash2 className="h-4 w-4" />
                        )}
                      </button>
                    </div>
                  </div>
                </li>
              ))}
            </ul>
          </>
        )}
      </section>
    </div>
  );
}
