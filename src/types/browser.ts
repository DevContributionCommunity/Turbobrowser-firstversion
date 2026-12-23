export type SiteCategory = 'All' | 'Search' | 'Video' | 'Social' | 'News' | 'Tools';

export type SearchEngineId = 'google' | 'duckduckgo' | 'bing';

export type StudioView = 'browser' | 'sites' | 'studio' | 'guide';

export interface AccountGroup {
  id: string;
  name: string;
  emailHint?: string;
  color: string;
  profileId: string;
  isOther?: boolean;
  createdAt: number;
}

export interface QuickSite {
  id: string;
  name: string;
  url: string;
  category: Exclude<SiteCategory, 'All'>;
  accent: string;
  createdAt: number;
  profileId?: string;
  profileLabel?: string;
  groupId?: string;
}

export interface BookmarkItem {
  id: string;
  title: string;
  url: string;
  addedAt: number;
}

export interface HistoryItem {
  id: string;
  title: string;
  url: string;
  visitedAt: number;
}

export interface BrowserTab {
  id: string;
  title: string;
  url: string;
  historyStack: string[];
  historyIndex: number;
  isIncognito: boolean;
  isDesktopMode: boolean;
  isLoading: boolean;
  progress: number;
  openedFromTabTitle?: string;
  profileId?: string;
  profileLabel?: string;
}

export interface BrowserConfig {
  appName: string;
  packageId: string;
  accentColor: string;
  searchEngine: SearchEngineId;
  adBlockEnabled: boolean;
  popupBlockEnabled: boolean;
  backgroundPlayEnabled: boolean;
  desktopModeDefault: boolean;
}

export interface GeneratedFile {
  path: string;
  language: 'kotlin' | 'xml' | 'yaml' | 'gradle' | 'properties' | 'markdown';
  label: string;
  summary: string;
  content: string;
}
