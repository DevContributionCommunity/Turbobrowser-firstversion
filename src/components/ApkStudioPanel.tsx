import { useMemo, useState } from 'react';
import { Check, Copy, Download, Moon, Sun } from 'lucide-react';
import type { BrowserConfig, QuickSite, SearchEngineId } from '../types/browser';
import { ACCENT_SWATCHES, SEARCH_ENGINES } from '../lib/browserUtils';
import { generateAndroidProjectFiles } from '../lib/androidProjectGenerator';

interface ApkStudioPanelProps {
  config: BrowserConfig;
  sites: QuickSite[];
  isDark: boolean;
  onToggleTheme: () => void;
  onUpdateConfig: (patch: Partial<BrowserConfig>) => void;
  onCopyText: (text: string, label: string) => void;
  onDownloadZip: () => void;
  isExporting: boolean;
}

export function ApkStudioPanel({
  config,
  sites,
  isDark,
  onToggleTheme,
  onUpdateConfig,
  onCopyText,
  onDownloadZip,
  isExporting,
}: ApkStudioPanelProps) {
  const files = useMemo(() => generateAndroidProjectFiles(config, sites), [config, sites]);
  const [selectedPath, setSelectedPath] = useState(files[1]?.path ?? files[0].path);
  const [copiedPath, setCopiedPath] = useState<string | null>(null);

  const selectedFile = files.find((f) => f.path === selectedPath) ?? files[0];

  const handleCopy = (path: string, content: string) => {
    onCopyText(content, selectedFile.label);
    setCopiedPath(path);
    setTimeout(() => setCopiedPath((prev) => (prev === path ? null : prev)), 1800);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h2 className="font-display text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
            APK Studio & Kotlin Source
          </h2>
          <p className="mt-1.5 max-w-2xl text-sm text-slate-600 dark:text-slate-400">
            अपना नाम, पैकेज ID और रंग सेट करें — नीचे का असली Android Kotlin और GitHub Actions कोड तुरंत अपडेट हो जाता है।
          </p>
        </div>

        <button
          type="button"
          onClick={onToggleTheme}
          className="inline-flex h-10 items-center gap-2 rounded-lg border border-slate-200 bg-white px-3.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50 dark:border-slate-700 dark:bg-[#131A26] dark:text-slate-200 dark:hover:bg-[#1B2434]"
        >
          {isDark ? <Sun className="h-4 w-4 text-amber-400" /> : <Moon className="h-4 w-4 text-slate-600" />}
          <span>{isDark ? 'Light theme' : 'Dark theme'}</span>
        </button>
      </div>

      {/* Brand & Engine Configuration */}
      <div className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#131A26]">
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="cfg-name" className="mb-1.5 block text-xs font-medium text-slate-700 dark:text-slate-300">
              Android App Name
            </label>
            <input
              id="cfg-name"
              type="text"
              value={config.appName}
              onChange={(e) => onUpdateConfig({ appName: e.target.value })}
              placeholder="TurboBrowser"
              className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 text-sm text-slate-900 outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-[#0B0F17] dark:text-white"
            />
          </div>

          <div>
            <label htmlFor="cfg-pkg" className="mb-1.5 block text-xs font-medium text-slate-700 dark:text-slate-300">
              Package ID (applicationId)
            </label>
            <input
              id="cfg-pkg"
              type="text"
              value={config.packageId}
              onChange={(e) => onUpdateConfig({ packageId: e.target.value })}
              placeholder="com.turbobrowser.app"
              className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 font-mono text-xs text-slate-900 outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-[#0B0F17] dark:text-white"
            />
          </div>

          <div>
            <label htmlFor="cfg-search" className="mb-1.5 block text-xs font-medium text-slate-700 dark:text-slate-300">
              Default Search Engine
            </label>
            <select
              id="cfg-search"
              value={config.searchEngine}
              onChange={(e) => onUpdateConfig({ searchEngine: e.target.value as SearchEngineId })}
              className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 text-sm text-slate-900 outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-[#0B0F17] dark:text-white"
            >
              {Object.entries(SEARCH_ENGINES).map(([id, engine]) => (
                <option key={id} value={id}>
                  {engine.name}
                </option>
              ))}
            </select>
          </div>

          <div>
            <span className="mb-1.5 block text-xs font-medium text-slate-700 dark:text-slate-300">
              Brand Accent Color
            </span>
            <div className="flex h-11 items-center gap-2.5">
              {ACCENT_SWATCHES.map((sw) => {
                const active = config.accentColor === sw.value;
                return (
                  <button
                    key={sw.value}
                    type="button"
                    title={sw.name}
                    onClick={() => onUpdateConfig({ accentColor: sw.value })}
                    className={`h-8 w-8 rounded-full transition-transform ${
                      active
                        ? 'scale-110 ring-2 ring-slate-900 ring-offset-2 dark:ring-white dark:ring-offset-[#131A26]'
                        : 'hover:scale-105'
                    }`}
                    style={{ backgroundColor: sw.value }}
                  />
                );
              })}
            </div>
          </div>
        </div>

        <div className="mt-5 flex flex-wrap items-center gap-6 border-t border-slate-200 pt-4 dark:border-slate-800">
          <label className="flex cursor-pointer items-center gap-2.5 text-xs font-medium text-slate-700 dark:text-slate-300">
            <input
              type="checkbox"
              checked={config.adBlockEnabled}
              onChange={(e) => onUpdateConfig({ adBlockEnabled: e.target.checked })}
              className="h-4 w-4 rounded accent-blue-600"
            />
            <span>Ad & tracker shield (70+ networks + CSS)</span>
          </label>

          <label className="flex cursor-pointer items-center gap-2.5 text-xs font-medium text-slate-700 dark:text-slate-300">
            <input
              type="checkbox"
              checked={config.popupBlockEnabled}
              onChange={(e) => onUpdateConfig({ popupBlockEnabled: e.target.checked })}
              className="h-4 w-4 rounded accent-blue-600"
            />
            <span>Block auto pop-up tabs</span>
          </label>

          <label className="flex cursor-pointer items-center gap-2.5 text-xs font-medium text-slate-700 dark:text-slate-300">
            <input
              type="checkbox"
              checked={config.backgroundPlayEnabled}
              onChange={(e) => onUpdateConfig({ backgroundPlayEnabled: e.target.checked })}
              className="h-4 w-4 rounded accent-blue-600"
            />
            <span>Background audio playback</span>
          </label>

          <label className="flex cursor-pointer items-center gap-2.5 text-xs font-medium text-slate-700 dark:text-slate-300">
            <input
              type="checkbox"
              checked={config.desktopModeDefault}
              onChange={(e) => onUpdateConfig({ desktopModeDefault: e.target.checked })}
              className="h-4 w-4 rounded accent-blue-600"
            />
            <span>Default to Desktop User-Agent</span>
          </label>
        </div>
      </div>

      {/* Live Generated Source Inspector */}
      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-[#131A26]">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 px-4 py-3 dark:border-slate-800">
          <div className="flex items-center gap-2 overflow-x-auto pb-1 sm:pb-0">
            {files.slice(0, 6).map((file) => {
              const active = file.path === selectedFile.path;
              return (
                <button
                  key={file.path}
                  type="button"
                  onClick={() => setSelectedPath(file.path)}
                  className={`rounded-lg px-2.5 py-1.5 font-mono text-xs whitespace-nowrap shrink-0 transition-colors ${
                    active
                      ? 'bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-900'
                      : 'text-slate-600 hover:bg-slate-100 dark:text-slate-400 dark:hover:bg-[#1B2434]'
                  }`}
                >
                  {file.label}
                </button>
              );
            })}
            <select
              aria-label="Inspect more Android files"
              value={selectedFile.path}
              onChange={(e) => setSelectedPath(e.target.value)}
              className="h-8 rounded-lg border border-slate-200 bg-slate-50 px-2 text-xs text-slate-700 outline-none dark:border-slate-700 dark:bg-[#0B0F17] dark:text-slate-200"
            >
              {files.map((file) => (
                <option key={file.path} value={file.path}>
                  {file.label} ({file.language})
                </option>
              ))}
            </select>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => handleCopy(selectedFile.path, selectedFile.content)}
              className="inline-flex h-8 items-center gap-1.5 rounded-lg border border-slate-200 px-3 text-xs font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-[#1B2434]"
            >
              {copiedPath === selectedFile.path ? (
                <>
                  <Check className="h-3.5 w-3.5 text-emerald-500" />
                  <span>Copied</span>
                </>
              ) : (
                <>
                  <Copy className="h-3.5 w-3.5" />
                  <span>Copy</span>
                </>
              )}
            </button>
            <button
              type="button"
              onClick={onDownloadZip}
              disabled={isExporting}
              style={{ backgroundColor: config.accentColor }}
              className="inline-flex h-8 items-center gap-1.5 rounded-lg px-3 text-xs font-semibold text-white hover:opacity-95 disabled:opacity-60"
            >
              <Download className="h-3.5 w-3.5" />
              <span>ZIP ({files.length} files)</span>
            </button>
          </div>
        </div>

        <div className="border-b border-slate-200 bg-slate-50 px-4 py-2 text-xs text-slate-600 dark:border-slate-800 dark:bg-[#0B0F17]/70 dark:text-slate-400">
          <span className="font-mono text-[11px] text-slate-900 dark:text-slate-200">
            {selectedFile.path}
          </span>
          <span className="mx-2" aria-hidden="true">·</span>
          <span>{selectedFile.summary}</span>
        </div>

        <pre className="max-h-[380px] overflow-auto bg-[#0B0F17] p-4 font-mono text-[12px] leading-relaxed text-slate-200">
          <code>{selectedFile.content}</code>
        </pre>
      </div>
    </div>
  );
}
