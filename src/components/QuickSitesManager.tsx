import React, { useMemo, useState } from 'react';
import { ExternalLink, Plus, RotateCcw, Search, Trash2 } from 'lucide-react';
import type { AccountGroup, QuickSite, SiteCategory } from '../types/browser';
import { ACCENT_SWATCHES, getDisplayHost } from '../lib/browserUtils';
import { SiteIcon } from './SiteIcon';

const CATEGORIES: SiteCategory[] = ['All', 'Search', 'Video', 'Social', 'News', 'Tools'];

interface QuickSitesManagerProps {
  sites: QuickSite[];
  groups: AccountGroup[];
  accentColor: string;
  onAddSite: (
    name: string,
    url: string,
    category: Exclude<SiteCategory, 'All'>,
    accent: string,
    groupId?: string
  ) => void;
  onRemoveSite: (id: string) => void;
  onOpenSite: (url: string) => void;
  onResetDefaults: () => void;
}

export function QuickSitesManager({
  sites,
  groups,
  accentColor,
  onAddSite,
  onRemoveSite,
  onOpenSite,
  onResetDefaults,
}: QuickSitesManagerProps) {
  const [name, setName] = useState('');
  const [url, setUrl] = useState('');
  const [category, setCategory] = useState<Exclude<SiteCategory, 'All'>>('Tools');
  const [groupId, setGroupId] = useState<string>(() => groups[0]?.id || 'grp-other');
  const [siteAccent, setSiteAccent] = useState(accentColor);
  const [filterCategory, setFilterCategory] = useState<SiteCategory>('All');
  const [searchQuery, setSearchQuery] = useState('');

  const filtered = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return sites.filter((s) => {
      const catOk = filterCategory === 'All' || s.category === filterCategory;
      const qOk =
        !q ||
        s.name.toLowerCase().includes(q) ||
        s.url.toLowerCase().includes(q);
      return catOk && qOk;
    });
  }, [sites, filterCategory, searchQuery]);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim() || !url.trim()) return;
    onAddSite(name.trim(), url.trim(), category, siteAccent, groupId);
    setName('');
    setUrl('');
  };

  return (
    <div className="space-y-6">
      <div>
        <h2 className="font-display text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
          Quick Sites & Speed Dial
        </h2>
        <p className="mt-1.5 max-w-2xl text-sm text-slate-600 dark:text-slate-400">
          यहाँ जितनी चाहें वेबसाइटों के URL जोड़ें। ये सभी शॉर्टकट आपके लाइव प्रीव्यू और डाउनलोड होने वाले Android APK के{' '}
          <code className="font-mono text-xs">BrowserStore.kt</code> में अपने आप जुड़ जाते हैं।
        </p>
      </div>

      {/* Add Site Form */}
      <form
        onSubmit={handleSubmit}
        className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#131A26]"
      >
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="qs-name" className="mb-1.5 block text-xs font-medium text-slate-700 dark:text-slate-300">
              Website Name
            </label>
            <input
              id="qs-name"
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g. Cricbuzz"
              className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 text-sm text-slate-900 outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-[#0B0F17] dark:text-white"
            />
          </div>
          <div>
            <label htmlFor="qs-url" className="mb-1.5 block text-xs font-medium text-slate-700 dark:text-slate-300">
              Website URL
            </label>
            <input
              id="qs-url"
              type="text"
              required
              value={url}
              onChange={(e) => setUrl(e.target.value)}
              placeholder="https://www.cricbuzz.com"
              className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 font-mono text-xs text-slate-900 outline-none focus:border-blue-500 dark:border-slate-700 dark:bg-[#0B0F17] dark:text-white"
            />
          </div>
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-4">
          <div className="flex flex-wrap items-center gap-3">
            <select
              aria-label="Account Space"
              value={groups.some((g) => g.id === groupId) ? groupId : groups[0]?.id || ''}
              onChange={(e) => setGroupId(e.target.value)}
              className="h-10 rounded-lg border border-slate-200 bg-slate-50 px-3 text-xs font-medium text-slate-800 outline-none dark:border-slate-700 dark:bg-[#0B0F17] dark:text-slate-200"
            >
              {groups.map((grp) => (
                <option key={grp.id} value={grp.id}>
                  {grp.name}
                </option>
              ))}
            </select>

            <select
              aria-label="Category"
              value={category}
              onChange={(e) => setCategory(e.target.value as Exclude<SiteCategory, 'All'>)}
              className="h-10 rounded-lg border border-slate-200 bg-slate-50 px-3 text-xs font-medium text-slate-800 outline-none dark:border-slate-700 dark:bg-[#0B0F17] dark:text-slate-200"
            >
              {CATEGORIES.filter((c) => c !== 'All').map((cat) => (
                <option key={cat} value={cat}>
                  {cat}
                </option>
              ))}
            </select>

            <div className="flex items-center gap-1.5" role="group" aria-label="Tile color">
              {ACCENT_SWATCHES.map((sw) => (
                <button
                  key={sw.value}
                  type="button"
                  title={sw.name}
                  onClick={() => setSiteAccent(sw.value)}
                  className={`h-7 w-7 rounded-full transition-transform ${
                    siteAccent === sw.value ? 'scale-110 ring-2 ring-slate-900 ring-offset-2 dark:ring-white dark:ring-offset-[#131A26]' : ''
                  }`}
                  style={{ backgroundColor: sw.value }}
                />
              ))}
            </div>
          </div>

          <button
            type="submit"
            style={{ backgroundColor: accentColor }}
            className="inline-flex h-10 items-center gap-1.5 rounded-lg px-4 text-xs font-semibold text-white transition-transform hover:opacity-95 active:scale-[0.98]"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            <span>Add Website</span>
          </button>
        </div>
      </form>

      {/* Filter & Search Toolbar */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-wrap items-center gap-1 rounded-xl bg-slate-200/70 p-1 dark:bg-[#131A26]">
          {CATEGORIES.map((cat) => {
            const active = filterCategory === cat;
            return (
              <button
                key={cat}
                type="button"
                onClick={() => setFilterCategory(cat)}
                className={`rounded-lg px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                  active
                    ? 'bg-white text-slate-900 shadow-sm dark:bg-[#1B2434] dark:text-white'
                    : 'text-slate-600 hover:text-slate-900 dark:text-slate-400 dark:hover:text-white'
                }`}
              >
                {cat}
              </button>
            );
          })}
        </div>

        <div className="flex items-center gap-2">
          <div className="flex h-10 flex-1 items-center gap-2 rounded-lg border border-slate-200 bg-white px-3 sm:w-52 dark:border-slate-800 dark:bg-[#131A26]">
            <Search className="h-3.5 w-3.5 shrink-0 text-slate-400" aria-hidden="true" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search sites..."
              className="w-full min-w-0 bg-transparent text-xs text-slate-900 outline-none dark:text-white"
            />
          </div>
          <button
            type="button"
            onClick={onResetDefaults}
            title="Reset default sites"
            className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-500 hover:text-slate-900 dark:border-slate-800 dark:bg-[#131A26] dark:text-slate-400 dark:hover:text-white"
          >
            <RotateCcw className="h-4 w-4" />
          </button>
        </div>
      </div>

      {/* Sites List */}
      <div className="divide-y divide-slate-200 overflow-hidden rounded-2xl border border-slate-200 bg-white dark:divide-slate-800 dark:border-slate-800 dark:bg-[#131A26]">
        {filtered.length === 0 ? (
          <div className="p-10 text-center text-sm text-slate-500 dark:text-slate-400">
            No websites match your filter. Add a new URL above to include it in your APK.
          </div>
        ) : (
          filtered.map((site) => (
            <div
              key={site.id}
              className="flex min-h-[64px] items-center justify-between gap-4 px-4 py-3 transition-colors hover:bg-slate-50 dark:hover:bg-[#1B2434]/60"
            >
              <button
                type="button"
                onClick={() => onOpenSite(site.url)}
                className="flex min-w-0 flex-1 items-center gap-3.5 text-left"
              >
                <SiteIcon
                  name={site.name}
                  url={site.url}
                  fallbackColor={site.accent}
                  className="h-10 w-10 shrink-0 rounded-xl [&>svg]:h-5 [&>svg]:w-5 [&>span]:text-base"
                />
                <div className="min-w-0">
                  <div className="truncate text-sm font-semibold text-slate-900 dark:text-white">
                    {site.name}
                  </div>
                  <div className="flex items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
                    <span className="truncate font-mono">{getDisplayHost(site.url)}</span>
                    <span aria-hidden="true">·</span>
                    <span>{groups.find((g) => g.id === site.groupId)?.name || 'Other'}</span>
                    <span aria-hidden="true">·</span>
                    <span>{site.category}</span>
                  </div>
                </div>
              </button>

              <div className="flex items-center gap-1 shrink-0">
                <button
                  type="button"
                  onClick={() => onOpenSite(site.url)}
                  aria-label={`Open ${site.name}`}
                  className="flex h-10 w-10 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-200/70 hover:text-slate-900 dark:text-slate-400 dark:hover:bg-slate-800 dark:hover:text-white"
                >
                  <ExternalLink className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={() => onRemoveSite(site.id)}
                  aria-label={`Delete ${site.name}`}
                  className="flex h-10 w-10 items-center justify-center rounded-lg text-slate-400 hover:bg-red-50 hover:text-red-500 dark:hover:bg-red-950/40"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
}
