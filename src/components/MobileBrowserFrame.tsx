import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  Bookmark,
  ChevronRight,
  Clock,
  ExternalLink,
  Globe,
  Headphones,
  Home,
  Lock,
  Monitor,
  MoreHorizontal,
  Plus,
  RotateCw,
  Search,
  Shield,
  ShieldAlert,
  Smartphone,
  Star,
  Trash2,
  X,
  EyeOff,
} from 'lucide-react';
import type {
  BookmarkItem,
  BrowserConfig,
  BrowserTab,
  HistoryItem,
  QuickSite,
} from '../types/browser';
import {
  deriveTitleFromUrl,
  formatShortTime,
  getDisplayHost,
  SEARCH_ENGINES,
} from '../lib/browserUtils';

const LOGO_SRC = '/src/assets/images/turbobrowser_logo_1797941989591.jpg';

interface MobileBrowserFrameProps {
  config: BrowserConfig;
  tabs: BrowserTab[];
  activeTab: BrowserTab;
  quickSites: QuickSite[];
  bookmarks: BookmarkItem[];
  history: HistoryItem[];
  onNavigate: (input: string) => void;
  onBack: () => void;
  onForward: () => void;
  onReload: () => void;
  onGoHome: () => void;
  onCreateTab: (url?: string, isIncognito?: boolean, openedFromTitle?: string) => void;
  onSwitchTab: (id: string) => void;
  onCloseTab: (id: string) => void;
  onCloseAllTabs: () => void;
  onToggleBookmark: (title: string, url: string) => void;
  onRemoveBookmark: (id: string) => void;
  onClearHistory: () => void;
  onToggleDesktopTab: () => void;
  onToggleAdBlock: () => void;
  onTogglePopupBlock: () => void;
  onToggleBackgroundPlay: () => void;
  onQuickAddSite: (name: string, url: string) => void;
}

type OverlaySheet = 'none' | 'tabs' | 'menu' | 'bookmarks' | 'history' | 'addSite';

export function MobileBrowserFrame({
  config,
  tabs,
  activeTab,
  quickSites,
  bookmarks,
  history,
  onNavigate,
  onBack,
  onForward,
  onReload,
  onGoHome,
  onCreateTab,
  onSwitchTab,
  onCloseTab,
  onCloseAllTabs,
  onToggleBookmark,
  onRemoveBookmark,
  onClearHistory,
  onToggleDesktopTab,
  onToggleAdBlock,
  onTogglePopupBlock,
  onToggleBackgroundPlay,
  onQuickAddSite,
}: MobileBrowserFrameProps) {
  const [addressDraft, setAddressDraft] = useState('');
  const [isEditingAddress, setIsEditingAddress] = useState(false);
  const [sheet, setSheet] = useState<OverlaySheet>('none');
  const [historyFilter, setHistoryFilter] = useState('');
  const [newSiteName, setNewSiteName] = useState('');
  const [newSiteUrl, setNewSiteUrl] = useState('');
  const [logoFailed, setLogoFailed] = useState(false);
  const [isHoldingTabs, setIsHoldingTabs] = useState(false);

  const holdTimerRef = useRef<number | null>(null);
  const holdTriggeredRef = useRef(false);
  const dockSwipeStartXRef = useRef<number | null>(null);
  const carouselRef = useRef<HTMLDivElement | null>(null);

  const hasUrl = Boolean(activeTab.url);
  const canGoBack = hasUrl && (activeTab.historyIndex > 0 || activeTab.historyStack.length > 0);
  const canGoForward = activeTab.historyIndex < activeTab.historyStack.length - 1;
  const isCurrentBookmarked = hasUrl && bookmarks.some((b) => b.url === activeTab.url);

  useEffect(() => {
    if (sheet === 'tabs' && carouselRef.current) {
      const targetEl = carouselRef.current.querySelector<HTMLElement>(
        `[data-tab-card="${activeTab.id}"]`
      );
      if (targetEl) {
        targetEl.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
      }
    }
  }, [sheet, activeTab.id]);

  useEffect(() => {
    return () => {
      if (holdTimerRef.current) window.clearTimeout(holdTimerRef.current);
    };
  }, []);

  const clearHoldTimer = () => {
    if (holdTimerRef.current) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
    setIsHoldingTabs(false);
  };

  const handleTabsPointerDown = () => {
    holdTriggeredRef.current = false;
    setIsHoldingTabs(true);
    holdTimerRef.current = window.setTimeout(() => {
      holdTriggeredRef.current = true;
      setIsHoldingTabs(false);
      setSheet('tabs');
    }, 380);
  };

  const handleTabsPointerUp = () => {
    const alreadyOpened = holdTriggeredRef.current;
    clearHoldTimer();
    if (!alreadyOpened) {
      setSheet((prev) => (prev === 'tabs' ? 'none' : 'tabs'));
    }
  };

  const handleDockPointerDown = (e: React.PointerEvent<HTMLElement>) => {
    dockSwipeStartXRef.current = e.clientX;
  };

  const handleDockPointerUp = (e: React.PointerEvent<HTMLElement>) => {
    if (dockSwipeStartXRef.current === null) return;
    const deltaX = e.clientX - dockSwipeStartXRef.current;
    dockSwipeStartXRef.current = null;
    if (Math.abs(deltaX) > 60 && tabs.length > 1) {
      const currentIdx = tabs.findIndex((t) => t.id === activeTab.id);
      const nextIdx =
        deltaX < 0
          ? (currentIdx + 1) % tabs.length
          : (currentIdx - 1 + tabs.length) % tabs.length;
      onSwitchTab(tabs[nextIdx].id);
    }
  };

  const filteredHistory = useMemo(() => {
    const q = historyFilter.trim().toLowerCase();
    if (!q) return history;
    return history.filter(
      (item) => item.title.toLowerCase().includes(q) || item.url.toLowerCase().includes(q)
    );
  }, [history, historyFilter]);

  const handleAddressSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!addressDraft.trim()) return;
    onNavigate(addressDraft);
    setIsEditingAddress(false);
  };

  const handleQuickAddSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newSiteName.trim() || !newSiteUrl.trim()) return;
    onQuickAddSite(newSiteName.trim(), newSiteUrl.trim());
    setNewSiteName('');
    setNewSiteUrl('');
    setSheet('none');
  };

  const accentStyle = { color: config.accentColor };
  const accentBgStyle = { backgroundColor: config.accentColor };

  return (
    <div className="flex flex-col items-center">
      {/* Realistic compact mobile device bezel */}
      <div className="relative flex w-full max-w-[390px] flex-col overflow-hidden rounded-[2rem] border border-slate-300 bg-[#F8FAFC] shadow-2xl shadow-slate-950/20 dark:border-slate-700/80 dark:bg-[#0B0F17] dark:shadow-black/60 h-[720px]">
        {/* Compact Phone Status Bar */}
        <div className="flex h-7 shrink-0 items-center justify-between bg-white px-5 text-[11px] font-medium text-slate-600 tabular-nums dark:bg-[#131A26] dark:text-slate-400">
          <span>09:41</span>
          <div className="h-3.5 w-16 rounded-full bg-slate-900/90 dark:bg-black/80" aria-hidden="true" />
          <span className="flex items-center gap-1.5">
            {activeTab.isIncognito ? 'Private' : '5G'}
          </span>
        </div>

        {/* Smart Address Bar */}
        <div
          className={`flex h-14 shrink-0 items-center gap-1.5 border-b px-2.5 transition-colors ${
            activeTab.isIncognito
              ? 'border-violet-500/30 bg-violet-950 text-white'
              : 'border-slate-200 bg-white dark:border-slate-800 dark:bg-[#131A26]'
          }`}
        >
          <button
            type="button"
            onClick={() => {
              onGoHome();
              setSheet('none');
            }}
            aria-label="Home"
            className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl text-slate-600 transition-colors hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800"
          >
            <Home className="h-4.5 w-4.5" />
          </button>

          <form onSubmit={handleAddressSubmit} className="min-w-0 flex-1">
            <div
              className={`flex h-10 items-center gap-2 rounded-xl px-3 transition-colors ${
                activeTab.isIncognito
                  ? 'bg-violet-900/70 text-violet-100'
                  : 'bg-slate-100 text-slate-900 dark:bg-[#1B2434] dark:text-slate-100'
              }`}
            >
              {hasUrl ? (
                <Lock className="h-3.5 w-3.5 shrink-0 text-emerald-500" aria-hidden="true" />
              ) : (
                <Search className="h-3.5 w-3.5 shrink-0 text-slate-400" aria-hidden="true" />
              )}
              <input
                type="text"
                value={isEditingAddress ? addressDraft : hasUrl ? getDisplayHost(activeTab.url) : ''}
                onFocus={() => {
                  setIsEditingAddress(true);
                  setAddressDraft(activeTab.url);
                }}
                onBlur={() => setIsEditingAddress(false)}
                onChange={(e) => setAddressDraft(e.target.value)}
                placeholder={`Search ${SEARCH_ENGINES[config.searchEngine].name} or URL`}
                aria-label="Address bar"
                className="w-full min-w-0 bg-transparent font-mono text-[12.5px] outline-none placeholder:font-sans placeholder:text-slate-400 dark:placeholder:text-slate-500"
              />
            </div>
          </form>

          <button
            type="button"
            onClick={() => hasUrl && onToggleBookmark(activeTab.title, activeTab.url)}
            disabled={!hasUrl}
            aria-label={isCurrentBookmarked ? 'Remove bookmark' : 'Save bookmark'}
            className="flex h-11 w-10 shrink-0 items-center justify-center rounded-xl text-slate-500 transition-colors hover:bg-slate-100 disabled:opacity-35 dark:text-slate-400 dark:hover:bg-slate-800"
          >
            <Star
              className="h-4.5 w-4.5"
              style={isCurrentBookmarked ? { color: config.accentColor, fill: config.accentColor } : undefined}
            />
          </button>

          <button
            type="button"
            onClick={onReload}
            disabled={!hasUrl}
            aria-label="Refresh page"
            className="flex h-11 w-10 shrink-0 items-center justify-center rounded-xl text-slate-600 transition-colors hover:bg-slate-100 disabled:opacity-35 dark:text-slate-300 dark:hover:bg-slate-800"
          >
            <RotateCw className={`h-4 w-4 ${activeTab.isLoading ? 'animate-spin' : ''}`} />
          </button>
        </div>

        {/* Loading Progress Strip */}
        <div className="h-[3px] w-full shrink-0 bg-transparent">
          {activeTab.isLoading && (
            <div
              className="h-full transition-all duration-150"
              style={{ width: `${activeTab.progress}%`, backgroundColor: config.accentColor }}
            />
          )}
        </div>

        {/* Main Viewport */}
        <div className="relative flex-1 overflow-y-auto px-4 py-5">
          {!hasUrl ? (
            /* Home / Speed Dial View */
            <div className="space-y-6">
              <div className="flex flex-col items-center pt-3 text-center">
                <div className="mb-3 h-16 w-16 overflow-hidden rounded-2xl shadow-lg shadow-blue-950/20">
                  {!logoFailed ? (
                    <img
                      src={LOGO_SRC}
                      alt={`${config.appName} logo`}
                      referrerPolicy="no-referrer"
                      onError={() => setLogoFailed(true)}
                      className="h-full w-full scale-[1.2] object-cover"
                    />
                  ) : (
                    <div
                      className="flex h-full w-full items-center justify-center text-white font-display text-2xl font-bold"
                      style={accentBgStyle}
                    >
                      {(config.appName.trim()[0] || 'T').toUpperCase()}
                    </div>
                  )}
                </div>
                <h2 className="font-display text-xl font-bold tracking-tight text-slate-900 dark:text-white">
                  {config.appName.trim() || 'TurboBrowser'}
                </h2>
                <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                  {activeTab.isIncognito ? 'Private session · History paused' : `Multi-tab engine · ${quickSites.length} quick sites`}
                </p>
              </div>

              {/* Search Entry */}
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  const form = e.currentTarget;
                  const input = form.elements.namedItem('homeSearch') as HTMLInputElement | null;
                  if (input?.value.trim()) {
                    onNavigate(input.value);
                    input.value = '';
                  }
                }}
              >
                <div className="flex h-12 items-center gap-2.5 rounded-2xl border border-slate-200 bg-white px-4 shadow-sm dark:border-slate-800 dark:bg-[#131A26]">
                  <Search className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
                  <input
                    name="homeSearch"
                    type="text"
                    placeholder={`Search with ${SEARCH_ENGINES[config.searchEngine].name} or enter URL`}
                    className="w-full min-w-0 bg-transparent text-sm text-slate-900 outline-none placeholder:text-slate-400 dark:text-white dark:placeholder:text-slate-500"
                  />
                </div>
              </form>

              {/* Quick Sites Grid */}
              <div>
                <div className="mb-3 flex items-center justify-between">
                  <span className="text-xs font-semibold text-slate-700 dark:text-slate-300">
                    Speed Dial
                  </span>
                  <button
                    type="button"
                    onClick={() => setSheet('addSite')}
                    className="inline-flex min-h-[36px] items-center gap-1 rounded-lg px-2 text-xs font-medium hover:bg-slate-200/70 dark:hover:bg-slate-800"
                    style={accentStyle}
                  >
                    <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Add Site</span>
                  </button>
                </div>

                <div className="grid grid-cols-4 gap-y-4 gap-x-2">
                  {quickSites.slice(0, 12).map((site) => (
                    <button
                      key={site.id}
                      type="button"
                      onClick={() => onNavigate(site.url)}
                      className="group flex flex-col items-center gap-1.5 rounded-xl p-1.5 transition-transform active:scale-95"
                    >
                      <div
                        className="flex h-12 w-12 items-center justify-center rounded-2xl text-base font-bold text-white shadow-sm transition-transform group-hover:-translate-y-0.5"
                        style={{ backgroundColor: site.accent }}
                      >
                        {site.name.trim().charAt(0).toUpperCase()}
                      </div>
                      <span className="w-full truncate text-center text-[11px] font-medium text-slate-700 dark:text-slate-300">
                        {site.name}
                      </span>
                    </button>
                  ))}
                  <button
                    type="button"
                    onClick={() => setSheet('addSite')}
                    className="flex flex-col items-center gap-1.5 rounded-xl p-1.5 transition-transform active:scale-95"
                  >
                    <div className="flex h-12 w-12 items-center justify-center rounded-2xl border border-dashed border-slate-300 text-slate-500 dark:border-slate-700 dark:text-slate-400">
                      <Plus className="h-5 w-5" />
                    </div>
                    <span className="text-[11px] font-medium text-slate-500 dark:text-slate-400">
                      Add URL
                    </span>
                  </button>
                </div>
              </div>

              {/* Subtle Feature Summary */}
              <div className="border-t border-slate-200 pt-4 text-xs text-slate-500 dark:border-slate-800 dark:text-slate-400">
                <div className="flex items-center justify-between py-1">
                  <span>Ad & tracker filter</span>
                  <span className="font-medium text-slate-800 dark:text-slate-200">
                    {config.adBlockEnabled ? 'Active' : 'Off'}
                  </span>
                </div>
                <div className="flex items-center justify-between py-1">
                  <span>New tab links</span>
                  <span className="font-medium text-slate-800 dark:text-slate-200">
                    Open inside app
                  </span>
                </div>
              </div>
            </div>
          ) : (
            /* Active Page View (Honest Native WebView Preview) */
            <div className="space-y-4">
              {activeTab.openedFromTabTitle && (
                <div className="text-[11px] text-slate-500 dark:text-slate-400">
                  Opened in a new internal tab from{' '}
                  <span className="font-medium text-slate-800 dark:text-slate-200">
                    {activeTab.openedFromTabTitle}
                  </span>
                </div>
              )}

              <div className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#131A26]">
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <div className="flex items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
                      <Globe className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                      <span className="truncate font-mono">{getDisplayHost(activeTab.url)}</span>
                    </div>
                    <h3 className="mt-1.5 font-display text-lg font-bold text-slate-900 dark:text-white break-words">
                      {activeTab.title}
                    </h3>
                  </div>
                  <div
                    className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-sm font-bold text-white"
                    style={accentBgStyle}
                  >
                    {deriveTitleFromUrl(activeTab.url).charAt(0).toUpperCase()}
                  </div>
                </div>

                <p className="mt-3 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
                  यह वेब प्रीव्यू है (ब्राउज़र सुरक्षा के कारण यहाँ iframe में बाहरी साइटें ब्लॉक रहती हैं)। जब आप{' '}
                  <strong className="font-semibold text-slate-900 dark:text-slate-200">
                    {config.appName} APK
                  </strong>{' '}
                  मोबाइल में इंस्टॉल करेंगे, तो यह वेबसाइट असली Android{' '}
                  <code className="font-mono text-[11px]">WebView</code> के अंदर सीधे खुलेगी।
                </p>

                <div className="mt-4 flex flex-wrap gap-2">
                  <a
                    href={activeTab.url}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex h-10 items-center gap-1.5 rounded-lg border border-slate-200 px-3 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800"
                  >
                    <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Open externally</span>
                  </a>
                </div>
              </div>

              {/* Demonstrate target="_blank" internal tab interception */}
              <div className="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#131A26]">
                <h4 className="text-xs font-semibold text-slate-800 dark:text-slate-200">
                  Test internal new-tab link (no Chrome)
                </h4>
                <p className="mt-1 text-[11.5px] leading-relaxed text-slate-500 dark:text-slate-400">
                  असली APK में <code className="font-mono text-[10.5px]">onCreateWindow()</code> हर नए लिंक को अंदर ही नए टैब में खोलता है। नीचे क्लिक करके देखें:
                </p>
                <div className="mt-3 space-y-2">
                  {[
                    { label: 'Wikipedia Article', url: 'https://www.wikipedia.org/wiki/Web_browser' },
                    { label: 'GitHub Trending', url: 'https://github.com/trending' },
                    { label: 'YouTube Music', url: 'https://music.youtube.com' },
                  ].map((link) => (
                    <button
                      key={link.url}
                      type="button"
                      onClick={() => onCreateTab(link.url, activeTab.isIncognito, activeTab.title)}
                      className="flex min-h-[44px] w-full items-center justify-between rounded-xl bg-slate-50 px-3.5 text-left transition-colors hover:bg-slate-100 dark:bg-[#1B2434] dark:hover:bg-slate-800"
                    >
                      <div className="min-w-0">
                        <div className="truncate text-xs font-medium text-slate-900 dark:text-slate-100">
                          {link.label}
                        </div>
                        <div className="truncate font-mono text-[10.5px] text-slate-500 dark:text-slate-400">
                          Opens in new {config.appName} tab
                        </div>
                      </div>
                      <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" />
                    </button>
                  ))}
                </div>
              </div>

              {/* Active Tab Mode Metadata */}
              <div className="flex items-center justify-center gap-2 text-[11px] text-slate-500 dark:text-slate-400">
                <span>{activeTab.isDesktopMode ? 'Desktop UA' : 'Mobile UA'}</span>
                <span aria-hidden="true">·</span>
                <span>{config.adBlockEnabled ? 'Ads blocked' : 'Ads allowed'}</span>
                <span aria-hidden="true">·</span>
                <span>{activeTab.isIncognito ? 'Incognito' : 'Normal tab'}</span>
              </div>
            </div>
          )}

          {/* Overlay Sheets inside Phone Frame */}
          {sheet !== 'none' && (
            <div className="fixed inset-0 z-10 hidden" aria-hidden="true" />
          )}
        </div>

        {/* Full-Screen Android Recent-Apps Style Horizontal Tab Carousel */}
        {sheet === 'tabs' && (
          <div className="absolute inset-0 z-30 flex flex-col justify-between bg-[#0B0F17]/85 py-6 backdrop-blur-xl">
            {/* Top Bar */}
            <div className="flex items-center justify-between px-5">
              <h3 className="font-display text-base font-bold text-white tabular-nums">
                Open Tabs ({tabs.length})
              </h3>
              <button
                type="button"
                onClick={() => setSheet('none')}
                className="rounded-lg px-2.5 py-1.5 text-xs font-semibold hover:bg-white/10"
                style={accentStyle}
              >
                Done
              </button>
            </div>

            {/* Horizontal Snapping Card Carousel with Peeking Neighbors */}
            <div
              ref={carouselRef}
              className="flex flex-1 snap-x snap-mandatory items-center gap-4 overflow-x-auto px-11 py-4"
            >
              {tabs.map((tab) => {
                const isActive = tab.id === activeTab.id;
                const badgeColor = tab.isIncognito ? '#7C3AED' : config.accentColor;
                const host = tab.url ? getDisplayHost(tab.url) : 'Speed Dial Home';

                return (
                  <div
                    key={tab.id}
                    data-tab-card={tab.id}
                    className={`flex h-full max-h-[430px] w-[262px] shrink-0 snap-center flex-col transition-transform duration-200 ${
                      isActive ? 'scale-100 opacity-100' : 'scale-[0.93] opacity-85 hover:opacity-100'
                    }`}
                  >
                    {/* Header Above Card: Favicon Badge + Title + Close X */}
                    <div className="mb-2.5 flex items-center gap-2.5 px-1">
                      <span
                        className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg text-xs font-bold text-white shadow-sm"
                        style={{ backgroundColor: badgeColor }}
                      >
                        {tab.isIncognito ? <EyeOff className="h-3.5 w-3.5" /> : (tab.title.trim().charAt(0).toUpperCase() || 'T')}
                      </span>
                      <button
                        type="button"
                        onClick={() => {
                          onSwitchTab(tab.id);
                          setSheet('none');
                        }}
                        className="min-w-0 flex-1 truncate text-left text-sm font-semibold text-white"
                      >
                        {tab.isIncognito ? `Private · ${tab.title}` : tab.title}
                      </button>
                      <button
                        type="button"
                        onClick={() => onCloseTab(tab.id)}
                        aria-label={`Close ${tab.title}`}
                        className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-slate-300 transition-colors hover:bg-white/15 hover:text-white"
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>

                    {/* Tall Rounded Live Preview Card */}
                    <button
                      type="button"
                      onClick={() => {
                        onSwitchTab(tab.id);
                        setSheet('none');
                      }}
                      style={{ borderColor: isActive ? badgeColor : 'rgba(148,163,184,0.28)' }}
                      className="flex flex-1 flex-col overflow-hidden rounded-[24px] border-2 bg-[#131A26] text-left shadow-2xl shadow-black/50 transition-transform active:scale-[0.98]"
                    >
                      {/* Miniature Address Chrome */}
                      <div className="flex h-10 shrink-0 items-center gap-2 border-b border-slate-800 bg-[#0B0F17] px-3.5">
                        <Lock className="h-3 w-3 shrink-0 text-emerald-400" />
                        <span className="truncate font-mono text-[10.5px] text-slate-300">
                          {host}
                        </span>
                      </div>

                      {/* Card Body Miniature */}
                      {tab.url ? (
                        <div className="flex flex-1 flex-col justify-between p-4">
                          <div className="space-y-3">
                            <div
                              className="inline-flex h-11 w-11 items-center justify-center rounded-2xl text-lg font-bold text-white"
                              style={{ backgroundColor: badgeColor }}
                            >
                              {deriveTitleFromUrl(tab.url).charAt(0).toUpperCase()}
                            </div>
                            <div className="font-display text-lg font-bold leading-snug text-white line-clamp-2">
                              {tab.title}
                            </div>
                            <div className="space-y-2 pt-1">
                              <div className="h-2.5 w-full rounded bg-slate-800" />
                              <div className="h-2.5 w-5/6 rounded bg-slate-800" />
                              <div className="h-2.5 w-2/3 rounded bg-slate-800/80" />
                            </div>
                          </div>
                          <div className="space-y-2 border-t border-slate-800/90 pt-3">
                            <div className="h-14 w-full rounded-xl bg-[#1B2434]" />
                            <div className="flex items-center justify-between text-[10.5px] text-slate-400">
                              <span>Tap to switch instantly</span>
                              <span className="font-mono">{tab.isDesktopMode ? 'Desktop' : 'Mobile'}</span>
                            </div>
                          </div>
                        </div>
                      ) : (
                        <div className="flex flex-1 flex-col items-center justify-center p-5 text-center">
                          <div className="mb-3 h-12 w-12 overflow-hidden rounded-xl shadow-md">
                            {!logoFailed ? (
                              <img
                                src={LOGO_SRC}
                                alt=""
                                referrerPolicy="no-referrer"
                                className="h-full w-full scale-[1.2] object-cover"
                              />
                            ) : (
                              <div
                                className="flex h-full w-full items-center justify-center font-bold text-white"
                                style={{ backgroundColor: badgeColor }}
                              >
                                T
                              </div>
                            )}
                          </div>
                          <div className="font-display text-sm font-bold text-white">
                            {config.appName.trim() || 'TurboBrowser'}
                          </div>
                          <div className="mt-1 text-[11px] text-slate-400">
                            {tab.isIncognito ? 'Private session' : `${quickSites.length} Speed Dial sites`}
                          </div>
                          <div className="mt-5 grid w-full grid-cols-4 gap-2">
                            {quickSites.slice(0, 8).map((s) => (
                              <div
                                key={s.id}
                                className="flex h-9 items-center justify-center rounded-xl text-[11px] font-bold text-white"
                                style={{ backgroundColor: s.accent }}
                              >
                                {s.name.charAt(0).toUpperCase()}
                              </div>
                            ))}
                          </div>
                        </div>
                      )}
                    </button>
                  </div>
                );
              })}
            </div>

            {/* Bottom Floating Action Row matching Android Recents */}
            <div className="flex items-center justify-center gap-5 px-6 pt-2">
              <button
                type="button"
                onClick={() => {
                  onCreateTab('', true);
                  setSheet('none');
                }}
                className="flex h-11 min-w-[86px] items-center justify-center gap-1.5 rounded-full border border-violet-400/40 bg-violet-600/25 px-4 text-xs font-semibold text-violet-100 transition-colors hover:bg-violet-600/40"
              >
                <EyeOff className="h-3.5 w-3.5" />
                <span>Private</span>
              </button>

              <button
                type="button"
                onClick={() => {
                  onCloseAllTabs();
                  setSheet('none');
                }}
                aria-label="Close all tabs"
                title="Close all tabs"
                className="flex h-14 w-14 items-center justify-center rounded-full border border-white/25 bg-white/20 text-white shadow-xl backdrop-blur-md transition-transform hover:scale-105 hover:bg-white/30 active:scale-95"
              >
                <X className="h-6 w-6" />
              </button>

              <button
                type="button"
                onClick={() => {
                  onCreateTab('', false);
                  setSheet('none');
                }}
                style={accentBgStyle}
                className="flex h-11 min-w-[86px] items-center justify-center gap-1 rounded-full px-4 text-xs font-semibold text-white shadow-lg transition-transform hover:opacity-95 active:scale-95"
              >
                <Plus className="h-4 w-4" />
                <span>New</span>
              </button>
            </div>
          </div>
        )}

        {/* In-Phone Bottom Sheets (Menu / Bookmarks / History / Add Site) */}
        {sheet !== 'none' && sheet !== 'tabs' && (
          <div className="absolute inset-0 z-20 flex flex-col justify-end bg-black/50 backdrop-blur-[2px]">
            <button
              type="button"
              aria-label="Close panel"
              className="flex-1 w-full cursor-default"
              onClick={() => setSheet('none')}
            />
            <div className="max-h-[78%] overflow-y-auto rounded-t-3xl border-t border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#131A26]">
              <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-slate-300 dark:bg-slate-700" />

              {sheet === 'menu' && (
                <div className="space-y-1.5">
                  <h3 className="mb-2 font-display text-sm font-bold text-slate-900 dark:text-white">
                    Browser Menu
                  </h3>
                  {[
                    {
                      icon: Bookmark,
                      label: 'Bookmarks',
                      meta: `${bookmarks.length} saved`,
                      action: () => setSheet('bookmarks'),
                    },
                    {
                      icon: Clock,
                      label: 'History',
                      meta: `${history.length} visited`,
                      action: () => setSheet('history'),
                    },
                    {
                      icon: Plus,
                      label: 'Add Website Shortcut',
                      meta: 'Speed Dial',
                      action: () => setSheet('addSite'),
                    },
                    {
                      icon: EyeOff,
                      label: 'New Private Tab',
                      meta: 'No history',
                      action: () => {
                        onCreateTab('', true);
                        setSheet('none');
                      },
                    },
                    {
                      icon: Shield,
                      label: 'Ad & Tracker Shield',
                      meta: config.adBlockEnabled ? 'ON' : 'OFF',
                      action: () => onToggleAdBlock(),
                    },
                    {
                      icon: ShieldAlert,
                      label: 'Pop-up Blocker',
                      meta: config.popupBlockEnabled ? 'ON' : 'OFF',
                      action: () => onTogglePopupBlock(),
                    },
                    {
                      icon: Headphones,
                      label: 'Background Audio Play',
                      meta: config.backgroundPlayEnabled ? 'ON' : 'OFF',
                      action: () => onToggleBackgroundPlay(),
                    },
                    {
                      icon: activeTab.isDesktopMode ? Smartphone : Monitor,
                      label: activeTab.isDesktopMode ? 'Switch to Mobile Site' : 'Request Desktop Site',
                      meta: activeTab.isDesktopMode ? 'Desktop' : 'Mobile',
                      action: () => {
                        onToggleDesktopTab();
                        setSheet('none');
                      },
                    },
                  ].map((item) => {
                    const Icon = item.icon;
                    return (
                      <button
                        key={item.label}
                        type="button"
                        onClick={item.action}
                        className="flex min-h-[48px] w-full items-center justify-between rounded-xl px-3 transition-colors hover:bg-slate-100 dark:hover:bg-[#1B2434]"
                      >
                        <span className="flex items-center gap-3 text-sm font-medium text-slate-800 dark:text-slate-100">
                          <Icon className="h-4.5 w-4.5 text-slate-500 dark:text-slate-400" />
                          <span>{item.label}</span>
                        </span>
                        <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                          {item.meta}
                        </span>
                      </button>
                    );
                  })}
                </div>
              )}

              {sheet === 'bookmarks' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      Bookmarks
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('menu')}
                      className="text-xs font-medium text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Back
                    </button>
                  </div>
                  {bookmarks.length === 0 ? (
                    <p className="py-8 text-center text-xs text-slate-500 dark:text-slate-400">
                      No bookmarks saved yet. Open a website and tap the star icon.
                    </p>
                  ) : (
                    <div className="space-y-1.5">
                      {bookmarks.map((bm) => (
                        <div
                          key={bm.id}
                          className="flex min-h-[48px] items-center justify-between gap-2 rounded-xl bg-slate-50 px-3 py-2 dark:bg-[#1B2434]"
                        >
                          <button
                            type="button"
                            onClick={() => {
                              onNavigate(bm.url);
                              setSheet('none');
                            }}
                            className="min-w-0 flex-1 text-left"
                          >
                            <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                              {bm.title}
                            </div>
                            <div className="truncate font-mono text-[10.5px] text-slate-500 dark:text-slate-400">
                              {getDisplayHost(bm.url)}
                            </div>
                          </button>
                          <button
                            type="button"
                            aria-label={`Remove ${bm.title}`}
                            onClick={() => onRemoveBookmark(bm.id)}
                            className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-slate-400 hover:text-red-500"
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}

              {sheet === 'history' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      History
                    </h3>
                    <div className="flex items-center gap-3">
                      {history.length > 0 && (
                        <button
                          type="button"
                          onClick={onClearHistory}
                          className="text-xs font-medium text-red-500 hover:underline"
                        >
                          Clear all
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => setSheet('menu')}
                        className="text-xs font-medium text-slate-500 hover:text-slate-900 dark:hover:text-white"
                      >
                        Back
                      </button>
                    </div>
                  </div>

                  {history.length > 0 && (
                    <input
                      type="text"
                      value={historyFilter}
                      onChange={(e) => setHistoryFilter(e.target.value)}
                      placeholder="Filter history..."
                      className="h-10 w-full rounded-xl bg-slate-100 px-3 text-xs text-slate-900 outline-none dark:bg-[#1B2434] dark:text-white"
                    />
                  )}

                  {filteredHistory.length === 0 ? (
                    <p className="py-8 text-center text-xs text-slate-500 dark:text-slate-400">
                      {history.length === 0 ? 'Browsing history is empty.' : 'No matching history entries.'}
                    </p>
                  ) : (
                    <div className="space-y-1.5">
                      {filteredHistory.map((item) => (
                        <button
                          key={item.id}
                          type="button"
                          onClick={() => {
                            onNavigate(item.url);
                            setSheet('none');
                          }}
                          className="flex min-h-[48px] w-full items-center justify-between gap-2 rounded-xl bg-slate-50 px-3 py-2 text-left transition-colors hover:bg-slate-100 dark:bg-[#1B2434] dark:hover:bg-slate-800"
                        >
                          <div className="min-w-0 flex-1">
                            <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                              {item.title}
                            </div>
                            <div className="truncate font-mono text-[10.5px] text-slate-500 dark:text-slate-400">
                              {getDisplayHost(item.url)}
                            </div>
                          </div>
                          <span className="shrink-0 text-[10.5px] text-slate-400 tabular-nums">
                            {formatShortTime(item.visitedAt)}
                          </span>
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              )}

              {sheet === 'addSite' && (
                <form onSubmit={handleQuickAddSubmit} className="space-y-3">
                  <div className="flex items-center justify-between">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      Add Website to Speed Dial
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('none')}
                      className="text-xs font-medium text-slate-500"
                    >
                      Cancel
                    </button>
                  </div>
                  <input
                    type="text"
                    required
                    value={newSiteName}
                    onChange={(e) => setNewSiteName(e.target.value)}
                    placeholder="Site name (e.g. Cricbuzz)"
                    className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 text-sm text-slate-900 outline-none dark:border-slate-700 dark:bg-[#1B2434] dark:text-white"
                  />
                  <input
                    type="text"
                    required
                    value={newSiteUrl}
                    onChange={(e) => setNewSiteUrl(e.target.value)}
                    placeholder="URL (e.g. cricbuzz.com)"
                    className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 font-mono text-xs text-slate-900 outline-none dark:border-slate-700 dark:bg-[#1B2434] dark:text-white"
                  />
                  <button
                    type="submit"
                    style={accentBgStyle}
                    className="h-11 w-full rounded-xl text-sm font-semibold text-white"
                  >
                    Save Shortcut
                  </button>
                </form>
              )}
            </div>
          </div>
        )}

        {/* Redesigned Bottom Thumb-Zone Navigation Dock (Tap, Hold for Recents, Swipe left/right to switch) */}
        <nav
          aria-label="Browser navigation"
          onPointerDown={handleDockPointerDown}
          onPointerUp={handleDockPointerUp}
          onPointerCancel={() => {
            dockSwipeStartXRef.current = null;
          }}
          className="grid h-16 shrink-0 grid-cols-5 items-center border-t border-slate-200 bg-white px-2 dark:border-slate-800 dark:bg-[#131A26]"
        >
          <button
            type="button"
            onClick={onBack}
            disabled={!canGoBack}
            aria-label="Back"
            className="flex h-11 items-center justify-center rounded-xl text-slate-700 transition-colors hover:bg-slate-100 disabled:opacity-30 dark:text-slate-200 dark:hover:bg-slate-800"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <button
            type="button"
            onClick={onForward}
            disabled={!canGoForward}
            aria-label="Forward"
            className="flex h-11 items-center justify-center rounded-xl text-slate-700 transition-colors hover:bg-slate-100 disabled:opacity-30 dark:text-slate-200 dark:hover:bg-slate-800"
          >
            <ArrowRight className="h-5 w-5" />
          </button>
          <div className="flex items-center justify-center">
            <button
              type="button"
              onClick={() => {
                onCreateTab('', false);
                setSheet('none');
              }}
              aria-label="New tab"
              style={accentBgStyle}
              className="flex h-11 w-11 items-center justify-center rounded-full text-white shadow-md shadow-blue-950/25 transition-transform hover:opacity-95 active:scale-95"
            >
              <Plus className="h-5 w-5" />
            </button>
          </div>
          <div className="flex items-center justify-center">
            <button
              type="button"
              onPointerDown={handleTabsPointerDown}
              onPointerUp={handleTabsPointerUp}
              onPointerLeave={clearHoldTimer}
              onPointerCancel={clearHoldTimer}
              aria-label={`Hold or tap tabs switcher, ${tabs.length} open`}
              title="Tap or hold to switch tabs"
              className={`flex h-11 w-11 items-center justify-center rounded-xl transition-transform hover:bg-slate-100 dark:hover:bg-slate-800 ${
                isHoldingTabs ? 'scale-90' : 'scale-100'
              }`}
            >
              <span
                style={isHoldingTabs ? { borderColor: config.accentColor, color: config.accentColor } : undefined}
                className="flex h-7 w-7 items-center justify-center rounded-lg border-2 border-slate-700 text-[11px] font-bold text-slate-800 tabular-nums transition-colors dark:border-slate-200 dark:text-slate-100"
              >
                {tabs.length}
              </span>
            </button>
          </div>
          <button
            type="button"
            onClick={() => setSheet(sheet === 'menu' ? 'none' : 'menu')}
            aria-label="Browser menu"
            className="flex h-11 items-center justify-center rounded-xl text-slate-700 transition-colors hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800"
          >
            <MoreHorizontal className="h-5 w-5" />
          </button>
        </nav>
      </div>
      <p className="mt-3 text-center text-[11.5px] text-slate-500 dark:text-slate-400">
        टैब बटन पर टैप या होल्ड करें · नीचे बार पर बाएँ/दाएँ स्वाइप से तुरंत टैब बदलें
      </p>
    </div>
  );
}
