import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  Copy,
  ExternalLink,
  Info,
} from 'lucide-react';
import { Link } from 'react-router-dom';
import type { DuplicateWarningDto, ValidationWarningDto } from '../../types/invoice';
import { formatCurrency, formatDate } from '../../utils/formatters';
import { ReviewStatusBadge } from './StatusBadges';

interface WarningsPanelProps {
  extractionNote?: string | null;
  validationWarnings: ValidationWarningDto[];
  duplicateWarnings: DuplicateWarningDto[];
  showSuccessWhenEmpty?: boolean;
}

export function WarningsPanel({
  extractionNote,
  validationWarnings,
  duplicateWarnings,
  showSuccessWhenEmpty = false,
}: WarningsPanelProps) {
  const hasAny =
    Boolean(extractionNote) ||
    validationWarnings.length > 0 ||
    duplicateWarnings.length > 0;

  if (!hasAny && !showSuccessWhenEmpty) {
    return null;
  }

  return (
    <div className="space-y-3">
      {extractionNote && (
        <div className="flex items-start gap-3 rounded-xl border border-sky-200 bg-sky-50 px-4 py-3 text-sky-900">
          <Info className="mt-0.5 h-4 w-4 shrink-0 text-sky-600" />
          <div className="text-xs leading-relaxed">
            <p className="font-semibold text-sky-950">Extraction Note</p>
            <p className="mt-0.5">{extractionNote}</p>
          </div>
        </div>
      )}

      {duplicateWarnings.length > 0 && (
        <div className="rounded-xl border border-orange-200 bg-orange-50/80 p-4">
          <div className="flex items-center gap-2 text-sm font-semibold text-orange-950">
            <Copy className="h-4 w-4 text-orange-600" />
            <span>
              {duplicateWarnings.length === 1
                ? 'Possible Duplicate Detected'
                : `${duplicateWarnings.length} Possible Duplicates Detected`}
            </span>
          </div>
          <p className="mt-1 text-xs text-orange-800">
            Matching records were found using normalized vendor name and invoice number.
            This invoice was not automatically rejected or approved—reviewer decision is required.
          </p>
          <ul className="mt-3 space-y-2">
            {duplicateWarnings.map((dup) => (
              <li
                key={dup.matchingInvoiceId}
                className="flex flex-col gap-2 rounded-lg border border-orange-200/80 bg-white px-3.5 py-2.5 sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="min-w-0 text-xs">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-semibold text-slate-900">
                      {dup.matchingVendorName ?? 'Unknown vendor'}
                    </span>
                    <span className="text-slate-400">•</span>
                    <span className="font-medium text-slate-700">
                      {dup.matchingInvoiceNumber ?? 'No number'}
                    </span>
                    <ReviewStatusBadge status={dup.matchingReviewStatus} />
                  </div>
                  <p className="mt-1 text-slate-500">
                    Date: {formatDate(dup.matchingInvoiceDate)} · Amount:{' '}
                    {formatCurrency(dup.matchingTotalAmount)}
                  </p>
                </div>
                <Link
                  to={`/invoices/${dup.matchingInvoiceId}`}
                  className="inline-flex shrink-0 items-center gap-1 text-xs font-medium text-indigo-600 hover:text-indigo-700"
                >
                  Open match
                  <ExternalLink className="h-3.5 w-3.5" />
                </Link>
              </li>
            ))}
          </ul>
        </div>
      )}

      {validationWarnings.length > 0 && (
        <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2 text-sm font-semibold text-slate-900">
              <AlertTriangle className="h-4 w-4 text-amber-500" />
              <span>Validation Warnings ({validationWarnings.length})</span>
            </div>
            <span className="text-[11px] font-medium text-slate-500">
              Advisory — human review required
            </span>
          </div>
          <ul className="mt-3 divide-y divide-slate-100">
            {validationWarnings.map((warning, index) => {
              const isError = warning.severity === 'ERROR';
              return (
                <li
                  key={`${warning.code}-${warning.field}-${index}`}
                  className="flex items-start gap-2.5 py-2.5 first:pt-1 last:pb-0"
                >
                  {isError ? (
                    <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-500" />
                  ) : (
                    <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-500" />
                  )}
                  <div className="min-w-0 flex-1 text-xs">
                    <div className="flex flex-wrap items-center gap-2">
                      <span
                        className={[
                          'rounded px-1.5 py-0.5 text-[10px] font-semibold uppercase tracking-wide',
                          isError
                            ? 'bg-rose-50 text-rose-700'
                            : 'bg-amber-50 text-amber-800',
                        ].join(' ')}
                      >
                        {warning.severity}
                      </span>
                      <span className="font-mono text-[11px] text-slate-500">
                        {warning.field}
                      </span>
                    </div>
                    <p className="mt-1 text-slate-700">{warning.message}</p>
                    {(warning.expectedValue !== null || warning.actualValue !== null) && (
                      <p className="mt-1 text-[11px] tabular-nums text-slate-500">
                        {warning.expectedValue !== null && (
                          <span>Expected: {warning.expectedValue.toFixed(2)}</span>
                        )}
                        {warning.expectedValue !== null && warning.actualValue !== null && (
                          <span className="mx-1.5">·</span>
                        )}
                        {warning.actualValue !== null && (
                          <span>Actual: {warning.actualValue.toFixed(2)}</span>
                        )}
                      </p>
                    )}
                  </div>
                </li>
              );
            })}
          </ul>
        </div>
      )}

      {!hasAny && showSuccessWhenEmpty && (
        <div className="flex items-center gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs font-medium text-emerald-800">
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
          <span>All deterministic checks passed with no duplicate matches detected.</span>
        </div>
      )}
    </div>
  );
}
