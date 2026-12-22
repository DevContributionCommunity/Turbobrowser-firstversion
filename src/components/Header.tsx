import { Download } from 'lucide-react';
import type { StudioView } from '../types/browser';

interface HeaderProps {
  appName: string;
  activeView: StudioView;
  onChangeView: (view: StudioView) => void;
  onDownloadZip: () => void;
  accentColor: string;
  isExporting: boolean;
}

const NAV_ITEMS: { id: StudioView; label: string }[] = [
  { id: 'browser', label: 'Browser' },
  { id: 'sites', label: 'Quick Sites' },
  { id: 'studio', label: 'APK Studio' },
  { id: 'guide', label: 'GitHub Guide' },
];

export function Header({
  appName,
  activeView,
  onChangeView,
  onDownloadZip,
  accentColor,
  isExporting,
}: HeaderProps) {
  return (
    <header className="sticky top-0 z-40 h-16 border-b border-slate-200/80 bg-white/90 backdrop-blur-md dark:border-slate-800/80 dark:bg-[#0B0F17]/90">
      <div className="mx-auto flex h-full max-w-[1440px] items-center justify-between gap-8 px-4 sm:px-6 lg:px-8">
        {/* Zone 1: Single text element wordmark */}
        <button
          type="button"
          onClick={() => onChangeView('browser')}
          className="font-display text-lg font-bold tracking-tight text-slate-900 whitespace-nowrap shrink-0 dark:text-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500 rounded-md"
        >
          {appName.trim() || 'TurboBrowser'}
        </button>

        {/* Zone 2: 4 clean single-line navigation links */}
        <nav
          aria-label="Primary navigation"
          className="hidden md:flex items-center gap-7 text-sm font-medium"
        >
          {NAV_ITEMS.map((item) => {
            const active = activeView === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onChangeView(item.id)}
                className={`relative py-2 whitespace-nowrap shrink-0 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500 rounded-sm ${
                  active
                    ? 'text-slate-900 dark:text-white'
                    : 'text-slate-500 hover:text-slate-900 dark:text-slate-400 dark:hover:text-slate-100'
                }`}
              >
                {item.label}
                {active && (
                  <span
                    className="absolute bottom-0 left-0 right-0 h-0.5 rounded-full"
                    style={{ backgroundColor: accentColor }}
                  />
                )}
              </button>
            );
          })}
        </nav>

        {/* Zone 3: 1 primary action */}
        <div className="flex items-center shrink-0">
          <button
            type="button"
            onClick={onDownloadZip}
            disabled={isExporting}
            style={{ backgroundColor: accentColor }}
            className="inline-flex h-10 items-center gap-2 rounded-lg px-4 text-xs font-semibold text-white transition-transform hover:opacity-95 active:scale-[0.98] disabled:opacity-60 whitespace-nowrap shrink-0 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-blue-500"
          >
            <Download className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{isExporting ? 'Preparing...' : 'Download APK ZIP'}</span>
          </button>
        </div>
      </div>
    </header>
  );
}
