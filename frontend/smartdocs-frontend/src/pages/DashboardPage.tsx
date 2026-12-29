import {
  AlertTriangle,
  ArrowRight,
  CheckCircle2,
  Clock,
  Copy,
  FileText,
  RefreshCw,
  Upload,
  XCircle,
} from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertBanner } from '../components/invoices/AlertBanner';
import {
  DuplicateFlagBadge,
  ExtractionStatusBadge,
  ReviewStatusBadge,
} from '../components/invoices/StatusBadges';
import { listInvoices } from '../services/invoiceService';
import type { InvoiceSummaryResponse } from '../types/invoice';
import { extractApiError } from '../utils/apiError';
import { formatCurrency, formatDate } from '../utils/formatters';

export function DashboardPage() {
  const [invoices, setInvoices] = useState<InvoiceSummaryResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadDashboard = useCallback((signal?: AbortSignal) => {
    setLoading(true);
    setError(null);
    listInvoices(undefined, signal)
      .then((data) => {
        setInvoices(data);
      })
      .catch((err) => {
        if (signal?.aborted) {
          return;
        }
        setError(extractApiError(err, 'Failed to load invoice metrics.').message);
      })
      .finally(() => {
        if (!signal?.aborted) {
          setLoading(false);
        }
      });
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    loadDashboard(controller.signal);
    return () => controller.abort();
  }, [loadDashboard]);

  const stats = useMemo(() => {
    let pending = 0;
    let approved = 0;
    let rejected = 0;
    let withWarnings = 0;
    let duplicates = 0;

    for (const inv of invoices) {
      if (inv.reviewStatus === 'PENDING_REVIEW') pending += 1;
      else if (inv.reviewStatus === 'APPROVED') approved += 1;
      else if (inv.reviewStatus === 'REJECTED') rejected += 1;

      if (inv.validationWarningCount > 0) withWarnings += 1;
      if (inv.possibleDuplicate || inv.duplicateWarningCount > 0) duplicates += 1;
    }

    return {
      total: invoices.length,
      pending,
      approved,
      rejected,
      withWarnings,
      duplicates,
    };
  }, [invoices]);

  const recentInvoices = useMemo(() => invoices.slice(0, 5), [invoices]);

  const metricCards = [
    {
      label: 'Total Invoices',
      value: stats.total,
      helper:
        stats.withWarnings > 0 || stats.duplicates > 0
          ? `${stats.withWarnings} with warnings · ${stats.duplicates} flagged duplicate`
          : 'All uploaded invoices',
      icon: FileText,
      iconBg: 'bg-slate-100 text-slate-600',
      to: '/invoices',
    },
    {
      label: 'Pending Review',
      value: stats.pending,
      helper: 'Awaiting human decision',
      icon: Clock,
      iconBg: 'bg-amber-50 text-amber-600',
      to: '/invoices?status=PENDING_REVIEW',
    },
    {
      label: 'Approved',
      value: stats.approved,
      helper: 'Manually verified & approved',
      icon: CheckCircle2,
      iconBg: 'bg-emerald-50 text-emerald-600',
      to: '/invoices?status=APPROVED',
    },
    {
      label: 'Rejected',
      value: stats.rejected,
      helper: 'Rejected by reviewer',
      icon: XCircle,
      iconBg: 'bg-rose-50 text-rose-600',
      to: '/invoices?status=REJECTED',
    },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h2 className="text-lg font-semibold tracking-tight text-slate-900">
            Invoice Processing Overview
          </h2>
          <p className="text-sm text-slate-500">
            Live status counts and recent submissions from the SmartDocs backend.
          </p>
        </div>
        <div className="flex shrink-0 flex-wrap items-center gap-2.5">
          <button
            type="button"
            onClick={() => loadDashboard()}
            disabled={loading}
            className="inline-flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50 disabled:opacity-60"
          >
            <RefreshCw className={['h-4 w-4', loading ? 'animate-spin' : ''].join(' ')} />
            Refresh
          </button>
          <Link
            to="/upload"
            className="inline-flex items-center gap-2 rounded-lg bg-slate-900 px-3.5 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800"
          >
            <Upload className="h-4 w-4" />
            Upload Invoice
          </Link>
        </div>
      </div>

      {error && (
        <AlertBanner
          variant="error"
          title="Unable to load dashboard data"
          message={error}
        />
      )}

      <section aria-label="Invoice summary metrics">
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
          {metricCards.map(({ label, value, helper, icon: Icon, iconBg, to }) => (
            <Link
              key={label}
              to={to}
              className="group rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition-colors hover:border-indigo-200"
            >
              <div className="flex items-center justify-between">
                <p className="text-sm font-medium text-slate-600">{label}</p>
                <div
                  className={[
                    'flex h-8 w-8 items-center justify-center rounded-lg',
                    iconBg,
                  ].join(' ')}
                >
                  <Icon className="h-4 w-4" strokeWidth={1.9} />
                </div>
              </div>
              {loading ? (
                <div className="mt-3 h-8 w-16 animate-pulse rounded bg-slate-200" />
              ) : (
                <p className="mt-3 text-2xl font-semibold tabular-nums text-slate-900">
                  {error ? '—' : value}
                </p>
              )}
              <p className="mt-1 flex items-center justify-between text-xs text-slate-500">
                <span className="truncate">{helper}</span>
                <ArrowRight className="ml-2 h-3.5 w-3.5 shrink-0 text-slate-300 transition-transform group-hover:translate-x-0.5 group-hover:text-indigo-500" />
              </p>
            </Link>
          ))}
        </div>
      </section>

      <section className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
        <div className="flex items-center justify-between border-b border-slate-100 px-5 py-4">
          <div>
            <h3 className="text-sm font-semibold text-slate-900">Recent Invoices</h3>
            <p className="text-xs text-slate-500">
              Most recently uploaded documents awaiting or completing review.
            </p>
          </div>
          <Link
            to="/invoices"
            className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-700"
          >
            View all
            <ArrowRight className="h-3.5 w-3.5" />
          </Link>
        </div>

        {loading ? (
          <div className="space-y-3 p-5">
            {[0, 1, 2].map((row) => (
              <div key={row} className="h-12 animate-pulse rounded-lg bg-slate-100" />
            ))}
          </div>
        ) : error ? (
          <div className="px-6 py-12 text-center">
            <p className="text-sm font-medium text-slate-700">
              Could not retrieve recent invoices.
            </p>
            <button
              type="button"
              onClick={() => loadDashboard()}
              className="mt-3 inline-flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              Try again
            </button>
          </div>
        ) : recentInvoices.length === 0 ? (
          <div className="px-6 py-14 text-center">
            <div className="mx-auto flex h-11 w-11 items-center justify-center rounded-xl bg-slate-100 text-slate-400">
              <FileText className="h-5 w-5" />
            </div>
            <p className="mt-3 text-sm font-semibold text-slate-900">
              No invoices uploaded yet
            </p>
            <p className="mx-auto mt-1 max-w-sm text-xs text-slate-500">
              Upload a PDF, JPG, JPEG, or PNG invoice to extract details, run validation
              checks, and begin manual review.
            </p>
            <Link
              to="/upload"
              className="mt-4 inline-flex items-center gap-2 rounded-lg bg-slate-900 px-3.5 py-2 text-xs font-medium text-white hover:bg-slate-800"
            >
              <Upload className="h-3.5 w-3.5" />
              Upload First Invoice
            </Link>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50">
                <tr>
                  <th className="px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Vendor / File
                  </th>
                  <th className="whitespace-nowrap px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Invoice #
                  </th>
                  <th className="whitespace-nowrap px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Date
                  </th>
                  <th className="whitespace-nowrap px-5 py-3 text-right text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Total
                  </th>
                  <th className="whitespace-nowrap px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Extraction
                  </th>
                  <th className="whitespace-nowrap px-5 py-3 text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Review Status
                  </th>
                  <th className="whitespace-nowrap px-5 py-3 text-right text-xs font-semibold uppercase tracking-wider text-slate-500">
                    Action
                  </th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 bg-white">
                {recentInvoices.map((invoice) => (
                  <tr key={invoice.id} className="transition-colors hover:bg-slate-50/70">
                    <td className="px-5 py-3.5">
                      <div className="min-w-0">
                        <p className="truncate text-sm font-medium text-slate-900">
                          {invoice.vendorName ?? (
                            <span className="font-normal italic text-slate-400">
                              Unextracted vendor
                            </span>
                          )}
                        </p>
                        <p className="truncate text-xs text-slate-500">
                          {invoice.originalFilename}
                        </p>
                      </div>
                    </td>
                    <td className="whitespace-nowrap px-5 py-3.5 text-sm text-slate-700">
                      {invoice.invoiceNumber ?? '—'}
                    </td>
                    <td className="whitespace-nowrap px-5 py-3.5 text-sm text-slate-600">
                      {formatDate(invoice.invoiceDate)}
                    </td>
                    <td className="whitespace-nowrap px-5 py-3.5 text-right text-sm font-medium tabular-nums text-slate-900">
                      {formatCurrency(invoice.totalAmount, invoice.currency)}
                    </td>
                    <td className="whitespace-nowrap px-5 py-3.5">
                      <ExtractionStatusBadge status={invoice.extractionStatus} />
                    </td>
                    <td className="whitespace-nowrap px-5 py-3.5">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <ReviewStatusBadge status={invoice.reviewStatus} />
                        {invoice.possibleDuplicate && (
                          <span
                            className="inline-flex items-center text-orange-600"
                            title="Possible duplicate detected"
                          >
                            <Copy className="h-3.5 w-3.5" />
                          </span>
                        )}
                        {invoice.validationWarningCount > 0 && (
                          <span
                            className="inline-flex items-center gap-0.5 text-xs font-medium text-amber-700"
                            title={`${invoice.validationWarningCount} validation warning(s)`}
                          >
                            <AlertTriangle className="h-3.5 w-3.5" />
                            {invoice.validationWarningCount}
                          </span>
                        )}
                      </div>
                    </td>
                    <td className="whitespace-nowrap px-5 py-3.5 text-right">
                      <Link
                        to={`/invoices/${invoice.id}`}
                        className="inline-flex items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-700"
                      >
                        Review
                        <ArrowRight className="h-3.5 w-3.5" />
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {!loading && !error && recentInvoices.some((inv) => inv.possibleDuplicate) && (
          <div className="flex items-center gap-2 border-t border-slate-100 bg-orange-50/40 px-5 py-2.5 text-xs text-orange-800">
            <DuplicateFlagBadge />
            <span>Flagged duplicates remain pending until a human reviewer decides.</span>
          </div>
        )}
      </section>
    </div>
  );
}
