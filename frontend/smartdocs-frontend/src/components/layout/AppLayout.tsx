import { useState } from 'react';
import { Outlet, useLocation } from 'react-router-dom';
import { Header } from './Header';
import { Sidebar } from './Sidebar';

const pageMeta: Record<string, { title: string; subtitle: string }> = {
  '/': {
    title: 'Dashboard',
    subtitle: 'Overview of invoice extraction and verification workspace',
  },
  '/invoices': {
    title: 'Invoices',
    subtitle: 'Review, filter, and manage uploaded invoice records',
  },
  '/upload': {
    title: 'Upload Invoice',
    subtitle: 'Submit PDF, JPG, JPEG, or PNG invoices for extraction and validation',
  },
};

export function AppLayout() {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const location = useLocation();
  const meta =
    pageMeta[location.pathname] ??
    (location.pathname.startsWith('/invoices/')
      ? {
          title: 'Invoice Review',
          subtitle: 'Inspect extraction results, resolve warnings, and record a decision',
        }
      : {
          title: 'SmartDocs',
          subtitle: 'Invoice extraction and verification workspace',
        });

  return (
    <div className="min-h-screen bg-slate-50">
      <Sidebar
        mobileOpen={mobileMenuOpen}
        onClose={() => setMobileMenuOpen(false)}
      />

      <div className="flex min-h-screen flex-col lg:pl-64">
        <Header
          title={meta.title}
          subtitle={meta.subtitle}
          onOpenMenu={() => setMobileMenuOpen(true)}
        />

        <main className="flex-1 px-4 py-6 sm:px-6 lg:px-8">
          <div className="mx-auto max-w-6xl">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  );
}
