import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  Copy,
  Info,
  ScanText,
  Sparkles,
  XCircle,
} from 'lucide-react';
import type { ExtractionStatus, InvoiceReviewStatus } from '../../types/invoice';

const reviewStatusStyles: Record<
  InvoiceReviewStatus,
  { label: string; className: string; icon: typeof Clock }
> = {
  PENDING_REVIEW: {
    label: 'Pending Review',
    className: 'border-amber-200 bg-amber-50 text-amber-800',
    icon: Clock,
  },
  APPROVED: {
    label: 'Approved',
    className: 'border-emerald-200 bg-emerald-50 text-emerald-700',
    icon: CheckCircle2,
  },
  REJECTED: {
    label: 'Rejected',
    className: 'border-rose-200 bg-rose-50 text-rose-700',
    icon: XCircle,
  },
};

export function ReviewStatusBadge({ status }: { status: InvoiceReviewStatus }) {
  const config = reviewStatusStyles[status] ?? {
    label: status,
    className: 'border-slate-200 bg-slate-50 text-slate-700',
    icon: Info,
  };
  const Icon = config.icon;

  return (
    <span
      className={[
        'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-medium',
        config.className,
      ].join(' ')}
    >
      <Icon className="h-3.5 w-3.5 shrink-0" />
      {config.label}
    </span>
  );
}

const extractionStatusStyles: Record<
  ExtractionStatus,
  { label: string; className: string; icon: typeof Sparkles }
> = {
  EXTRACTED: {
    label: 'Extracted',
    className: 'border-emerald-200 bg-emerald-50 text-emerald-700',
    icon: Sparkles,
  },
  PARTIAL: {
    label: 'Partial',
    className: 'border-amber-200 bg-amber-50 text-amber-800',
    icon: AlertTriangle,
  },
  OCR_REQUIRED: {
    label: 'OCR Required',
    className: 'border-sky-200 bg-sky-50 text-sky-700',
    icon: ScanText,
  },
  AI_UNAVAILABLE: {
    label: 'AI Unavailable',
    className: 'border-slate-200 bg-slate-100 text-slate-700',
    icon: Info,
  },
};

export function ExtractionStatusBadge({ status }: { status: ExtractionStatus }) {
  const config = extractionStatusStyles[status] ?? {
    label: status,
    className: 'border-slate-200 bg-slate-50 text-slate-700',
    icon: Info,
  };
  const Icon = config.icon;

  return (
    <span
      className={[
        'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-medium',
        config.className,
      ].join(' ')}
    >
      <Icon className="h-3 w-3 shrink-0" />
      {config.label}
    </span>
  );
}

export function DuplicateFlagBadge({ count }: { count?: number }) {
  return (
    <span className="inline-flex items-center gap-1 whitespace-nowrap rounded-full border border-orange-200 bg-orange-50 px-2.5 py-0.5 text-xs font-medium text-orange-800">
      <Copy className="h-3 w-3 shrink-0" />
      {count && count > 1 ? `Possible Duplicate (${count})` : 'Possible Duplicate'}
    </span>
  );
}
