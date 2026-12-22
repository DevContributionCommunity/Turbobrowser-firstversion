import type { BrowserConfig, QuickSite, SearchEngineId } from '../types/browser';

export const SEARCH_ENGINES: Record<
  SearchEngineId,
  { name: string; baseUrl: string; homeUrl: string }
> = {
  google: {
    name: 'Google',
    baseUrl: 'https://www.google.com/search?q=',
    homeUrl: 'https://www.google.com',
  },
  duckduckgo: {
    name: 'DuckDuckGo',
    baseUrl: 'https://duckduckgo.com/?q=',
    homeUrl: 'https://duckduckgo.com',
  },
  bing: {
    name: 'Bing',
    baseUrl: 'https://www.bing.com/search?q=',
    homeUrl: 'https://www.bing.com',
  },
};

export const ACCENT_SWATCHES = [
  { name: 'Cobalt Blue', value: '#3B82F6' },
  { name: 'Electric Indigo', value: '#6366F1' },
  { name: 'Emerald Speed', value: '#10B981' },
  { name: 'Sunset Amber', value: '#F59E0B' },
  { name: 'Crimson Pulse', value: '#EF4444' },
  { name: 'Slate Graphite', value: '#64748B' },
];

export const DEFAULT_CONFIG: BrowserConfig = {
  appName: 'TurboBrowser',
  packageId: 'com.turbobrowser.app',
  accentColor: '#3B82F6',
  searchEngine: 'google',
  adBlockEnabled: true,
  popupBlockEnabled: true,
  backgroundPlayEnabled: true,
  desktopModeDefault: false,
};

export const DEFAULT_QUICK_SITES: QuickSite[] = [
  {
    id: 'site-google',
    name: 'Google',
    url: 'https://www.google.com',
    category: 'Search',
    accent: '#3B82F6',
    createdAt: 1734800000001,
  },
  {
    id: 'site-youtube',
    name: 'YouTube',
    url: 'https://m.youtube.com',
    category: 'Video',
    accent: '#EF4444',
    createdAt: 1734800000002,
  },
  {
    id: 'site-wikipedia',
    name: 'Wikipedia',
    url: 'https://www.wikipedia.org',
    category: 'News',
    accent: '#64748B',
    createdAt: 1734800000003,
  },
  {
    id: 'site-github',
    name: 'GitHub',
    url: 'https://github.com',
    category: 'Tools',
    accent: '#6366F1',
    createdAt: 1734800000004,
  },
  {
    id: 'site-reddit',
    name: 'Reddit',
    url: 'https://www.reddit.com',
    category: 'Social',
    accent: '#F97316',
    createdAt: 1734800000005,
  },
  {
    id: 'site-duckduckgo',
    name: 'DuckDuckGo',
    url: 'https://duckduckgo.com',
    category: 'Search',
    accent: '#F59E0B',
    createdAt: 1734800000006,
  },
  {
    id: 'site-cricbuzz',
    name: 'Cricbuzz',
    url: 'https://www.cricbuzz.com',
    category: 'News',
    accent: '#10B981',
    createdAt: 1734800000007,
  },
  {
    id: 'site-instagram',
    name: 'Instagram',
    url: 'https://www.instagram.com',
    category: 'Social',
    accent: '#EC4899',
    createdAt: 1734800000008,
  },
];

export function resolveInputToUrl(raw: string, searchEngine: SearchEngineId): string {
  const trimmed = raw.trim();
  if (!trimmed) return '';
  if (/^https?:\/\//i.test(trimmed)) return trimmed;
  if (trimmed.includes('.') && !trimmed.includes(' ')) return `https://${trimmed}`;
  return `${SEARCH_ENGINES[searchEngine].baseUrl}${encodeURIComponent(trimmed)}`;
}

export function normalizeUrlInput(raw: string): string {
  const trimmed = raw.trim();
  if (!trimmed) return '';
  if (/^https?:\/\//i.test(trimmed)) return trimmed;
  return `https://${trimmed}`;
}

export function getDisplayHost(url: string): string {
  if (!url) return '';
  try {
    return new URL(url).hostname.replace(/^www\./, '');
  } catch {
    return url;
  }
}

export function deriveTitleFromUrl(url: string): string {
  if (!url) return 'New Tab';
  try {
    const parsed = new URL(url);
    if (parsed.searchParams.get('q')) {
      return `Search: ${parsed.searchParams.get('q')}`;
    }
    const host = parsed.hostname.replace(/^(www\.|m\.)/, '');
    const core = host.split('.')[0] || host;
    return core.charAt(0).toUpperCase() + core.slice(1);
  } catch {
    return url;
  }
}

export function formatShortTime(ts: number): string {
  return new Date(ts).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
}

export function sanitizePackageId(pkg: string): string {
  const clean = pkg.toLowerCase().replace(/[^a-z0-9.]/g, '');
  if (!clean.includes('.')) return 'com.turbobrowser.app';
  return clean.replace(/\.{2,}/g, '.').replace(/^\.+|\.+$/g, '') || 'com.turbobrowser.app';
}

export function makeId(prefix: string): string {
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
}
