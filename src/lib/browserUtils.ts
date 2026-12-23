import type { AccountGroup, BrowserConfig, QuickSite, SearchEngineId } from '../types/browser';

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

export const GROUP_COLOR_SWATCHES = [
  { name: 'Cyan Blue', value: '#0EA5E9' },
  { name: 'Magenta', value: '#D946EF' },
  { name: 'Neon Green', value: '#22C55E' },
  { name: 'Amber Gold', value: '#F59E0B' },
  { name: 'Violet', value: '#8B5CF6' },
  { name: 'Coral Rose', value: '#F43F5E' },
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

export const DEFAULT_ACCOUNT_GROUPS: AccountGroup[] = [
  {
    id: 'grp-account-1',
    name: 'Account 1',
    emailHint: 'First Gmail profile',
    color: '#0EA5E9',
    profileId: 'acct_profile_1',
    createdAt: 1734800000001,
  },
  {
    id: 'grp-account-2',
    name: 'Account 2',
    emailHint: 'Second Gmail profile',
    color: '#D946EF',
    profileId: 'acct_profile_2',
    createdAt: 1734800000002,
  },
  {
    id: 'grp-other',
    name: 'Other',
    emailHint: 'General apps',
    color: '#F59E0B',
    profileId: 'default',
    isOther: true,
    createdAt: 1734800000003,
  },
];

export const DEFAULT_QUICK_SITES: QuickSite[] = [
  // Account 1 row
  {
    id: 'site-a1-github',
    name: 'GitHub',
    url: 'https://github.com',
    category: 'Tools',
    accent: '#24292F',
    createdAt: 1734800000011,
    groupId: 'grp-account-1',
    profileId: 'acct_profile_1',
    profileLabel: 'Account 1',
  },
  {
    id: 'site-a1-vercel',
    name: 'Vercel',
    url: 'https://vercel.com',
    category: 'Tools',
    accent: '#111827',
    createdAt: 1734800000012,
    groupId: 'grp-account-1',
    profileId: 'acct_profile_1',
    profileLabel: 'Account 1',
  },
  {
    id: 'site-a1-render',
    name: 'Render',
    url: 'https://render.com',
    category: 'Tools',
    accent: '#0F172A',
    createdAt: 1734800000013,
    groupId: 'grp-account-1',
    profileId: 'acct_profile_1',
    profileLabel: 'Account 1',
  },
  {
    id: 'site-a1-netlify',
    name: 'Netlify',
    url: 'https://www.netlify.com',
    category: 'Tools',
    accent: '#00C7B7',
    createdAt: 1734800000014,
    groupId: 'grp-account-1',
    profileId: 'acct_profile_1',
    profileLabel: 'Account 1',
  },
  {
    id: 'site-a1-aistudio',
    name: 'AI Studio',
    url: 'https://aistudio.google.com',
    category: 'Tools',
    accent: '#4285F4',
    createdAt: 1734800000015,
    groupId: 'grp-account-1',
    profileId: 'acct_profile_1',
    profileLabel: 'Account 1',
  },
  // Account 2 row
  {
    id: 'site-a2-github',
    name: 'GitHub',
    url: 'https://github.com',
    category: 'Tools',
    accent: '#24292F',
    createdAt: 1734800000021,
    groupId: 'grp-account-2',
    profileId: 'acct_profile_2',
    profileLabel: 'Account 2',
  },
  {
    id: 'site-a2-vercel',
    name: 'Vercel',
    url: 'https://vercel.com',
    category: 'Tools',
    accent: '#111827',
    createdAt: 1734800000022,
    groupId: 'grp-account-2',
    profileId: 'acct_profile_2',
    profileLabel: 'Account 2',
  },
  {
    id: 'site-a2-render',
    name: 'Render',
    url: 'https://render.com',
    category: 'Tools',
    accent: '#0F172A',
    createdAt: 1734800000023,
    groupId: 'grp-account-2',
    profileId: 'acct_profile_2',
    profileLabel: 'Account 2',
  },
  {
    id: 'site-a2-aistudio',
    name: 'AI Studio',
    url: 'https://aistudio.google.com',
    category: 'Tools',
    accent: '#4285F4',
    createdAt: 1734800000024,
    groupId: 'grp-account-2',
    profileId: 'acct_profile_2',
    profileLabel: 'Account 2',
  },
  // Other row
  {
    id: 'site-other-youtube',
    name: 'YouTube',
    url: 'https://m.youtube.com',
    category: 'Video',
    accent: '#EF4444',
    createdAt: 1734800000031,
    groupId: 'grp-other',
    profileId: 'default',
    profileLabel: '',
  },
  {
    id: 'site-other-discord',
    name: 'Discord',
    url: 'https://discord.com/app',
    category: 'Social',
    accent: '#5865F2',
    createdAt: 1734800000032,
    groupId: 'grp-other',
    profileId: 'default',
    profileLabel: '',
  },
  {
    id: 'site-other-telegram',
    name: 'Telegram',
    url: 'https://web.telegram.org',
    category: 'Social',
    accent: '#26A5E4',
    createdAt: 1734800000033,
    groupId: 'grp-other',
    profileId: 'default',
    profileLabel: '',
  },
  {
    id: 'site-other-whatsapp',
    name: 'WhatsApp',
    url: 'https://web.whatsapp.com',
    category: 'Social',
    accent: '#25D366',
    createdAt: 1734800000034,
    groupId: 'grp-other',
    profileId: 'default',
    profileLabel: '',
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
