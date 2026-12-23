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
    emailHint: 'Social & video profile',
    color: '#0EA5E9',
    profileId: 'acct_profile_1',
    createdAt: 1734800000001,
  },
  {
    id: 'grp-account-2',
    name: 'Account 2',
    emailHint: 'Dev & hosting profile',
    color: '#D946EF',
    profileId: 'acct_profile_2',
    createdAt: 1734800000002,
  },
  {
    id: 'grp-account-3',
    name: 'Account 3',
    emailHint: 'Google workspace profile',
    color: '#22C55E',
    profileId: 'acct_profile_3',
    createdAt: 1734800000003,
  },
  {
    id: 'grp-other',
    name: 'Other',
    emailHint: 'General apps',
    color: '#F59E0B',
    profileId: 'default',
    isOther: true,
    createdAt: 1734800000004,
  },
];

export const DEFAULT_QUICK_SITES: QuickSite[] = [
  // Account 1 — Social & Media
  {
    id: 'site-a1-youtube',
    name: 'YouTube',
    url: 'https://m.youtube.com',
    category: 'Video',
    accent: '#FF0000',
    createdAt: 1734800000011,
    groupId: 'grp-account-1',
    profileId: 'acct_profile_1',
    profileLabel: 'Account 1',
  },
  {
    id: 'site-a1-instagram',
    name: 'Instagram',
    url: 'https://www.instagram.com',
    category: 'Social',
    accent: '#E1306C',
    createdAt: 1734800000012,
    groupId: 'grp-account-1',
    profileId: 'acct_profile_1',
    profileLabel: 'Account 1',
  },
  {
    id: 'site-a1-facebook',
    name: 'Facebook',
    url: 'https://m.facebook.com',
    category: 'Social',
    accent: '#1877F2',
    createdAt: 1734800000013,
    groupId: 'grp-account-1',
    profileId: 'acct_profile_1',
    profileLabel: 'Account 1',
  },
  {
    id: 'site-a1-whatsapp',
    name: 'WhatsApp',
    url: 'https://web.whatsapp.com',
    category: 'Social',
    accent: '#25D366',
    createdAt: 1734800000014,
    groupId: 'grp-account-1',
    profileId: 'acct_profile_1',
    profileLabel: 'Account 1',
  },
  {
    id: 'site-a1-telegram',
    name: 'Telegram',
    url: 'https://web.telegram.org',
    category: 'Social',
    accent: '#26A5E4',
    createdAt: 1734800000015,
    groupId: 'grp-account-1',
    profileId: 'acct_profile_1',
    profileLabel: 'Account 1',
  },
  // Account 2 — Developer & Cloud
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
    id: 'site-a2-netlify',
    name: 'Netlify',
    url: 'https://www.netlify.com',
    category: 'Tools',
    accent: '#00C7B7',
    createdAt: 1734800000023,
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
    createdAt: 1734800000024,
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
    createdAt: 1734800000025,
    groupId: 'grp-account-2',
    profileId: 'acct_profile_2',
    profileLabel: 'Account 2',
  },
  // Account 3 — Google Productivity
  {
    id: 'site-a3-gmail',
    name: 'Gmail',
    url: 'https://mail.google.com',
    category: 'Tools',
    accent: '#EA4335',
    createdAt: 1734800000031,
    groupId: 'grp-account-3',
    profileId: 'acct_profile_3',
    profileLabel: 'Account 3',
  },
  {
    id: 'site-a3-drive',
    name: 'Drive',
    url: 'https://drive.google.com',
    category: 'Tools',
    accent: '#34A853',
    createdAt: 1734800000032,
    groupId: 'grp-account-3',
    profileId: 'acct_profile_3',
    profileLabel: 'Account 3',
  },
  {
    id: 'site-a3-docs',
    name: 'Docs',
    url: 'https://docs.google.com',
    category: 'Tools',
    accent: '#4285F4',
    createdAt: 1734800000033,
    groupId: 'grp-account-3',
    profileId: 'acct_profile_3',
    profileLabel: 'Account 3',
  },
  {
    id: 'site-a3-calendar',
    name: 'Calendar',
    url: 'https://calendar.google.com',
    category: 'Tools',
    accent: '#1A73E8',
    createdAt: 1734800000034,
    groupId: 'grp-account-3',
    profileId: 'acct_profile_3',
    profileLabel: 'Account 3',
  },
  {
    id: 'site-a3-maps',
    name: 'Maps',
    url: 'https://maps.google.com',
    category: 'Tools',
    accent: '#34A853',
    createdAt: 1734800000035,
    groupId: 'grp-account-3',
    profileId: 'acct_profile_3',
    profileLabel: 'Account 3',
  },
  // Other — General
  {
    id: 'site-other-google',
    name: 'Google',
    url: 'https://www.google.com',
    category: 'Search',
    accent: '#3B82F6',
    createdAt: 1734800000041,
    groupId: 'grp-other',
    profileId: 'default',
    profileLabel: '',
  },
  {
    id: 'site-other-wikipedia',
    name: 'Wikipedia',
    url: 'https://www.wikipedia.org',
    category: 'News',
    accent: '#64748B',
    createdAt: 1734800000042,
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
    createdAt: 1734800000043,
    groupId: 'grp-other',
    profileId: 'default',
    profileLabel: '',
  },
  {
    id: 'site-other-reddit',
    name: 'Reddit',
    url: 'https://www.reddit.com',
    category: 'Social',
    accent: '#FF4500',
    createdAt: 1734800000044,
    groupId: 'grp-other',
    profileId: 'default',
    profileLabel: '',
  },
  {
    id: 'site-other-cricbuzz',
    name: 'Cricbuzz',
    url: 'https://www.cricbuzz.com',
    category: 'News',
    accent: '#009270',
    createdAt: 1734800000045,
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
