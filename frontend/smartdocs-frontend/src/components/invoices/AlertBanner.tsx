import { AlertCircle, CheckCircle2, Info, X } from 'lucide-react';

interface AlertBannerProps {
  variant: 'error' | 'success' | 'info';
  title?: string;
  message: string;
  fieldErrors?: Record<string, string>;
  onDismiss?: () => void;
}

const variantConfig = {
  error: {
    container: 'border-rose-200 bg-rose-50 text-rose-800',
    iconClass: 'text-rose-600',
    Icon: AlertCircle,
  },
  success: {
    container: 'border-emerald-200 bg-emerald-50 text-emerald-800',
    iconClass: 'text-emerald-600',
    Icon: CheckCircle2,
  },
  info: {
    container: 'border-sky-200 bg-sky-50 text-sky-900',
    iconClass: 'text-sky-600',
    Icon: Info,
  },
};

export function AlertBanner({
  variant,
  title,
  message,
  fieldErrors,
  onDismiss,
}: AlertBannerProps) {
  const { container, iconClass, Icon } = variantConfig[variant];
  const entries = fieldErrors ? Object.entries(fieldErrors) : [];

  return (
    <div
      className={[
        'flex items-start gap-3 rounded-xl border px-4 py-3 text-sm',
        container,
      ].join(' ')}
      role={variant === 'error' ? 'alert' : 'status'}
    >
      <Icon className={['mt-0.5 h-4 w-4 shrink-0', iconClass].join(' ')} />
      <div className="min-w-0 flex-1">
        {title && <p className="font-semibold">{title}</p>}
        <p className={title ? 'mt-0.5 text-xs leading-relaxed opacity-90' : ''}>{message}</p>
        {entries.length > 0 && (
          <ul className="mt-2 list-disc space-y-0.5 pl-4 text-xs">
            {entries.map(([field, error]) => (
              <li key={field}>
                <span className="font-medium">{field}:</span> {error}
              </li>
            ))}
          </ul>
        )}
      </div>
      {onDismiss && (
        <button
          type="button"
          onClick={onDismiss}
          className="rounded-md p-1 opacity-70 hover:opacity-100"
          aria-label="Dismiss notification"
        >
          <X className="h-4 w-4" />
        </button>
      )}
    </div>
  );
}
