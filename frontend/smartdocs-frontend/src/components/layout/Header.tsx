import { Menu } from 'lucide-react';
import { useEffect, useState } from 'react';
import { fetchHealthStatus } from '../../services/healthService';

interface HeaderProps {
  title: string;
  subtitle: string;
  onOpenMenu: () => void;
}

type ConnectionState = 'checking' | 'online' | 'offline';

export function Header({ title, subtitle, onOpenMenu }: HeaderProps) {
  const [connection, setConnection] = useState<ConnectionState>('checking');

  useEffect(() => {
    const controller = new AbortController();

    fetchHealthStatus(controller.signal)
      .then((data) => {
        setConnection(data.status === 'UP' ? 'online' : 'offline');
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setConnection('offline');
        }
      });

    return () => controller.abort();
  }, []);

  const badgeConfig = {
    checking: {
      dot: 'bg-slate-400',
      label: 'Checking API…',
      container: 'border-slate-200 bg-slate-50 text-slate-600',
    },
    online: {
      dot: 'bg-emerald-500',
      label: 'API Online',
      container: 'border-emerald-200 bg-emerald-50 text-emerald-700',
    },
    offline: {
      dot: 'bg-slate-400',
      label: 'API Offline',
      container: 'border-slate-200 bg-slate-50 text-slate-600',
    },
  }[connection];

  return (
    <header className="sticky top-0 z-20 flex h-16 shrink-0 items-center justify-between gap-4 border-b border-slate-200 bg-white/95 px-4 backdrop-blur sm:px-6 lg:px-8">
      <div className="flex min-w-0 items-center gap-3">
        <button
          type="button"
          onClick={onOpenMenu}
          className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-slate-200 text-slate-600 hover:bg-slate-50 lg:hidden"
          aria-label="Open navigation menu"
        >
          <Menu className="h-5 w-5" />
        </button>
        <div className="min-w-0">
          <h1 className="truncate text-base font-semibold tracking-tight text-slate-900">
            {title}
          </h1>
          <p className="hidden truncate text-xs text-slate-500 sm:block">{subtitle}</p>
        </div>
      </div>

      <div
        className={[
          'inline-flex shrink-0 items-center gap-2 rounded-full border px-3 py-1 text-xs font-medium',
          badgeConfig.container,
        ].join(' ')}
        title="Live status from GET /api/health"
      >
        <span className={['h-1.5 w-1.5 rounded-full', badgeConfig.dot].join(' ')} />
        <span>{badgeConfig.label}</span>
      </div>
    </header>
  );
}
