import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowDown,
  ArrowLeft,
  ArrowRight,
  ArrowUp,
  Bookmark,
  Check,
  ChevronRight,
  Clock,
  ExternalLink,
  EyeOff,
  Globe,
  Headphones,
  Home,
  Lock,
  Monitor,
  MoreHorizontal,
  Pencil,
  Plus,
  RotateCcw,
  RotateCw,
  Search,
  Settings,
  Shield,
  ShieldAlert,
  ShieldCheck,
  Smartphone,
  Star,
  Trash2,
  UserPlus,
  X,
} from 'lucide-react';
import type {
  AccountGroup,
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
  GROUP_COLOR_SWATCHES,
  SEARCH_ENGINES,
} from '../lib/browserUtils';
import { SiteIcon } from './SiteIcon';
import { PatternLockModal, type PatternLockMode } from './PatternLockModal';

const LOGO_SRC = '/src/assets/images/turbobrowser_logo_1797941989591.jpg';

interface MobileBrowserFrameProps {
  config: BrowserConfig;
  tabs: BrowserTab[];
  activeTab: BrowserTab;
  accountGroups: AccountGroup[];
  quickSites: QuickSite[];
  bookmarks: BookmarkItem[];
  history: HistoryItem[];
  onNavigate: (input: string) => void;
  onBack: () => void;
  onForward: () => void;
  onReload: () => void;
  onGoHome: () => void;
  onCreateTab: (url?: string, isIncognito?: boolean, openedFromTitle?: string) => void;
  onCreateSeparateAccountTab: () => void;
  onOpenQuickSite: (site: QuickSite) => void;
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
  onQuickAddSite: (
    name: string,
    url: string,
    separateAccount?: boolean,
    accountLabel?: string,
    groupId?: string
  ) => void;
  onUpdateSite: (id: string, patch: { name?: string; url?: string; groupId?: string }) => void;
  onRemoveSite: (id: string) => void;
  onAddGroup: (name: string, color: string, emailHint?: string) => void;
  onUpdateGroup: (id: string, patch: Partial<Pick<AccountGroup, 'name' | 'color' | 'emailHint'>>) => void;
  onDeleteGroup: (id: string) => void;
  onMoveSiteInGroup: (groupId: string, siteId: string, direction: 'left' | 'right') => void;
  onClearAllDefaults: () => void;
  onRestoreDefaults: () => void;
  appLockEnabled: boolean;
  onSaveAppLockPattern: (pattern: number[]) => Promise<void>;
  onVerifyAppLockPattern: (pattern: number[]) => Promise<boolean>;
  onClearAppLockPattern: () => void;
  extAppLockEnabled: boolean;
  lockedAppIds: string[];
  onToggleExtAppLock: () => boolean;
  onToggleLockedAppId: (appId: string) => void;
}

const PREVIEW_INSTALLED_APPS = [
  { id: 'com.instagram.android', name: 'Instagram', color: '#E1306C' },
  { id: 'com.whatsapp', name: 'WhatsApp', color: '#25D366' },
  { id: 'com.phonepe.app', name: 'PhonePe', color: '#5F259F' },
  { id: 'com.google.android.youtube', name: 'YouTube', color: '#FF0000' },
  { id: 'org.telegram.messenger', name: 'Telegram', color: '#26A5E4' },
  { id: 'cris.org.in.prs.ima', name: 'IRCTC Rail Connect', color: '#2563EB' },
  { id: 'com.android.settings', name: 'Settings', color: '#475569' },
  { id: 'com.google.android.apps.photos', name: 'Photos', color: '#0EA5E9' },
];

function getProfileColor(profileId = 'default'): string {
  const palette = ['#10B981', '#F59E0B', '#EC4899', '#06B6D4', '#F97316', '#8B5CF6'];
  let hash = 0;
  for (let i = 0; i < profileId.length; i += 1) {
    hash = (hash * 31 + profileId.charCodeAt(i)) | 0;
  }
  return palette[Math.abs(hash) % palette.length];
}

type OverlaySheet =
  | 'none'
  | 'tabs'
  | 'menu'
  | 'settings'
  | 'bookmarks'
  | 'history'
  | 'addSite'
  | 'manageHome'
  | 'appLockMenu'
  | 'extAppLock';

export function MobileBrowserFrame({
  config,
  tabs,
  activeTab,
  accountGroups,
  quickSites,
  bookmarks,
  history,
  onNavigate,
  onBack,
  onForward,
  onReload,
  onGoHome,
  onCreateTab,
  onCreateSeparateAccountTab,
  onOpenQuickSite,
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
  onUpdateSite,
  onRemoveSite,
  onAddGroup,
  onUpdateGroup,
  onDeleteGroup,
  onMoveSiteInGroup,
  onClearAllDefaults,
  onRestoreDefaults,
  appLockEnabled,
  onSaveAppLockPattern,
  onVerifyAppLockPattern,
  onClearAppLockPattern,
  extAppLockEnabled,
  lockedAppIds,
  onToggleExtAppLock,
  onToggleLockedAppId,
}: MobileBrowserFrameProps) {
  const [addressDraft, setAddressDraft] = useState('');
  const [isEditingAddress, setIsEditingAddress] = useState(false);
  const [sheet, setSheet] = useState<OverlaySheet>('none');
  const [extAppFilter, setExtAppFilter] = useState('');
  const [lockOverlayMode, setLockOverlayMode] = useState<PatternLockMode | null>(() =>
    appLockEnabled ? 'UNLOCK' : null
  );
  const [lockPendingPattern, setLockPendingPattern] = useState<number[] | null>(null);
  const [lockErrorText, setLockErrorText] = useState<string | null>(null);
  const [historyFilter, setHistoryFilter] = useState('');
  const [newSiteName, setNewSiteName] = useState('');
  const [newSiteUrl, setNewSiteUrl] = useState('');
  const [newSiteGroupId, setNewSiteGroupId] = useState<string>('');
  const [newSiteSeparate, setNewSiteSeparate] = useState(false);
  const [newSiteAccountLabel, setNewSiteAccountLabel] = useState('');
  const [selectedManageGroupId, setSelectedManageGroupId] = useState<string>(
    () => accountGroups[0]?.id || ''
  );
  const [showNewGroupForm, setShowNewGroupForm] = useState(false);
  const [confirmClearAll, setConfirmClearAll] = useState(false);
  const [newGroupName, setNewGroupName] = useState('');
  const [newGroupColor, setNewGroupColor] = useState(GROUP_COLOR_SWATCHES[0].value);
  const [editingGroupId, setEditingGroupId] = useState<string | null>(null);
  const [editGroupName, setEditGroupName] = useState('');
  const [editGroupColor, setEditGroupColor] = useState(GROUP_COLOR_SWATCHES[0].value);
  const [editingSiteId, setEditingSiteId] = useState<string | null>(null);
  const [editSiteName, setEditSiteName] = useState('');
  const [editSiteUrl, setEditSiteUrl] = useState('');
  const [editSiteGroupId, setEditSiteGroupId] = useState('');
  const [logoFailed, setLogoFailed] = useState(false);
  const [isHoldingTabs, setIsHoldingTabs] = useState(false);
  const [showHoldIndicator, setShowHoldIndicator] = useState(false);
  const [dragTabId, setDragTabId] = useState<string | null>(null);
  const [dragOffsetY, setDragOffsetY] = useState(0);
  const [closingTabId, setClosingTabId] = useState<string | null>(null);

  const holdTimerRef = useRef<number | null>(null);
  const holdShowTimerRef = useRef<number | null>(null);
  const holdTriggeredRef = useRef(false);
  const dockDownPosRef = useRef<{ x: number; y: number } | null>(null);
  const addressInputRef = useRef<HTMLInputElement | null>(null);
  const carouselRef = useRef<HTMLDivElement | null>(null);
  const miniStripRef = useRef<HTMLDivElement | null>(null);
  const [focusedTabId, setFocusedTabId] = useState<string>(activeTab.id);
  const [recentsLiveMode, setRecentsLiveMode] = useState(false);
  const cardDragRef = useRef<{
    tabId: string;
    startX: number;
    startY: number;
    axis: 'none' | 'x' | 'y';
  } | null>(null);
  const suppressCardClickRef = useRef(false);

  const hasUrl = Boolean(activeTab.url);
  const canGoBack = hasUrl && (activeTab.historyIndex > 0 || activeTab.historyStack.length > 0);
  const canGoForward = activeTab.historyIndex < activeTab.historyStack.length - 1;
  const isCurrentBookmarked = hasUrl && bookmarks.some((b) => b.url === activeTab.url);

  useEffect(() => {
    if (sheet === 'tabs') {
      setFocusedTabId(activeTab.id);
      if (carouselRef.current) {
        const targetEl = carouselRef.current.querySelector<HTMLElement>(
          `[data-tab-card="${activeTab.id}"]`
        );
        if (targetEl) {
          targetEl.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
        }
      }
      if (miniStripRef.current) {
        const miniEl = miniStripRef.current.querySelector<HTMLElement>(
          `[data-mini-tab="${activeTab.id}"]`
        );
        if (miniEl) {
          miniEl.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
        }
      }
    }
  }, [sheet, activeTab.id]);

  useEffect(() => {
    if (tabs.length > 0 && !tabs.some((t) => t.id === focusedTabId)) {
      setFocusedTabId(activeTab.id);
    }
  }, [tabs, focusedTabId, activeTab.id]);

  const handleCarouselScroll = () => {
    const container = carouselRef.current;
    if (!container) return;
    const center = container.scrollLeft + container.clientWidth / 2;
    const cards = Array.from(container.querySelectorAll<HTMLElement>('[data-tab-card]'));
    let closestId: string | null = null;
    let closestDist = Infinity;
    for (const card of cards) {
      const cardCenter = card.offsetLeft + card.offsetWidth / 2;
      const dist = Math.abs(cardCenter - center);
      if (dist < closestDist) {
        closestDist = dist;
        closestId = card.dataset.tabCard || null;
      }
    }
    if (closestId && closestId !== focusedTabId) {
      setFocusedTabId(closestId);
      const miniEl = miniStripRef.current?.querySelector<HTMLElement>(
        `[data-mini-tab="${closestId}"]`
      );
      miniEl?.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
    }
  };

  const handleMiniTabClick = (tabId: string) => {
    if (tabId === focusedTabId) {
      onSwitchTab(tabId);
      setSheet('none');
      return;
    }
    setFocusedTabId(tabId);
    const bigCard = carouselRef.current?.querySelector<HTMLElement>(`[data-tab-card="${tabId}"]`);
    bigCard?.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
    const miniCard = miniStripRef.current?.querySelector<HTMLElement>(`[data-mini-tab="${tabId}"]`);
    miniCard?.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
  };

  const clearHoldTimer = () => {
    if (holdTimerRef.current) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
    if (holdShowTimerRef.current) {
      window.clearTimeout(holdShowTimerRef.current);
      holdShowTimerRef.current = null;
    }
    setIsHoldingTabs(false);
    setShowHoldIndicator(false);
  };

  useEffect(() => {
    return () => {
      clearHoldTimer();
    };
  }, []);

  const handleDockPointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (lockOverlayMode) return;
    clearHoldTimer();
    holdTriggeredRef.current = false;
    dockDownPosRef.current = { x: e.clientX, y: e.clientY };
    setIsHoldingTabs(true);

    holdShowTimerRef.current = window.setTimeout(() => {
      setShowHoldIndicator(true);
    }, 60);

    holdTimerRef.current = window.setTimeout(() => {
      holdTriggeredRef.current = true;
      clearHoldTimer();
      addressInputRef.current?.blur();
      setIsEditingAddress(false);
      setSheet('tabs');
    }, 250);
  };

  const handleDockPointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!dockDownPosRef.current) return;
    const dx = e.clientX - dockDownPosRef.current.x;
    const dy = e.clientY - dockDownPosRef.current.y;
    if (Math.hypot(dx, dy) > 48) {
      clearHoldTimer();
    }
  };

  const handleDockPointerUp = (e: React.PointerEvent<HTMLDivElement>) => {
    const start = dockDownPosRef.current;
    dockDownPosRef.current = null;
    const wasTriggered = holdTriggeredRef.current;
    clearHoldTimer();

    if (wasTriggered || !start) return;
    const deltaX = e.clientX - start.x;
    const deltaY = e.clientY - start.y;
    if (Math.abs(deltaX) > 60 && Math.abs(deltaX) > Math.abs(deltaY) * 1.4 && tabs.length > 1) {
      const currentIdx = tabs.findIndex((t) => t.id === activeTab.id);
      const nextIdx =
        deltaX < 0
          ? (currentIdx + 1) % tabs.length
          : (currentIdx - 1 + tabs.length) % tabs.length;
      onSwitchTab(tabs[nextIdx].id);
      return;
    }

    // If user performed a clean short tap directly on the Search/URL input, focus it now
    const target = e.target as HTMLElement | null;
    if (target === addressInputRef.current && Math.hypot(deltaX, deltaY) <= 24) {
      addressInputRef.current?.focus();
    }
  };

  const handleDockClickCapture = (e: React.MouseEvent<HTMLDivElement>) => {
    if (holdTriggeredRef.current) {
      holdTriggeredRef.current = false;
      e.preventDefault();
      e.stopPropagation();
    }
  };

  const handleCardPointerDown = (e: React.PointerEvent<HTMLDivElement>, tabId: string) => {
    if ((e.target as HTMLElement).closest('button[aria-label^="Close "]')) return;
    suppressCardClickRef.current = false;
    cardDragRef.current = {
      tabId,
      startX: e.clientX,
      startY: e.clientY,
      axis: 'none',
    };
  };

  const handleCardPointerMove = (e: React.PointerEvent<HTMLDivElement>, tabId: string) => {
    const drag = cardDragRef.current;
    if (!drag || drag.tabId !== tabId) return;
    const dx = e.clientX - drag.startX;
    const dy = e.clientY - drag.startY;

    if (drag.axis === 'none') {
      if (Math.abs(dy) > 10 && Math.abs(dy) > Math.abs(dx) * 1.15 && dy < 0) {
        drag.axis = 'y';
        suppressCardClickRef.current = true;
        e.currentTarget.setPointerCapture(e.pointerId);
        setDragTabId(tabId);
      } else if (Math.abs(dx) > 10 && Math.abs(dx) >= Math.abs(dy)) {
        drag.axis = 'x';
      }
    }

    if (drag.axis === 'y') {
      const clampedY = Math.min(18, dy);
      setDragOffsetY(clampedY);
    }
  };

  const handleCardPointerUp = (tabId: string) => {
    const drag = cardDragRef.current;
    cardDragRef.current = null;
    if (!drag || drag.tabId !== tabId || drag.axis !== 'y') return;

    if (dragOffsetY < -95) {
      setClosingTabId(tabId);
      setDragOffsetY(-480);
      window.setTimeout(() => {
        onCloseTab(tabId);
        setClosingTabId(null);
        setDragTabId(null);
        setDragOffsetY(0);
      }, 180);
    } else {
      setDragTabId(null);
      setDragOffsetY(0);
    }
  };

  const handleCardPointerCancel = () => {
    cardDragRef.current = null;
    setDragTabId(null);
    setDragOffsetY(0);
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

  const openAddSiteForGroup = (groupId: string) => {
    setNewSiteName('');
    setNewSiteUrl('');
    setNewSiteGroupId(groupId);
    setNewSiteSeparate(false);
    setNewSiteAccountLabel('');
    setSheet('addSite');
  };

  const handleQuickAddSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newSiteName.trim() || !newSiteUrl.trim()) return;
    onQuickAddSite(
      newSiteName.trim(),
      newSiteUrl.trim(),
      newSiteSeparate,
      newSiteAccountLabel.trim(),
      newSiteGroupId || accountGroups[0]?.id
    );
    setNewSiteName('');
    setNewSiteUrl('');
    setNewSiteSeparate(false);
    setNewSiteAccountLabel('');
    setSheet('none');
  };

  const handleAddGroupSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newGroupName.trim()) return;
    onAddGroup(newGroupName.trim(), newGroupColor);
    setNewGroupName('');
    setShowNewGroupForm(false);
    const nextIdx = (GROUP_COLOR_SWATCHES.findIndex((s) => s.value === newGroupColor) + 1) % GROUP_COLOR_SWATCHES.length;
    setNewGroupColor(GROUP_COLOR_SWATCHES[nextIdx].value);
  };

  useEffect(() => {
    if (accountGroups.length === 0) {
      setSelectedManageGroupId('');
      return;
    }
    if (!accountGroups.some((g) => g.id === selectedManageGroupId)) {
      setSelectedManageGroupId(accountGroups[0].id);
    }
  }, [accountGroups, selectedManageGroupId]);

  const handlePatternComplete = async (pattern: number[]): Promise<'ok' | 'next' | 'error'> => {
    if (!lockOverlayMode) return 'ok';
    setLockErrorText(null);

    if (lockOverlayMode === 'UNLOCK') {
      const valid = await onVerifyAppLockPattern(pattern);
      if (valid) {
        window.setTimeout(() => setLockOverlayMode(null), 180);
        return 'ok';
      }
      setLockErrorText('Wrong pattern — try again');
      return 'error';
    }

    if (lockOverlayMode === 'SET_PATTERN') {
      if (pattern.length < 4) {
        setLockErrorText('Connect at least 4 dots');
        return 'error';
      }
      setLockPendingPattern(pattern);
      window.setTimeout(() => {
        setLockErrorText(null);
        setLockOverlayMode('CONFIRM_PATTERN');
      }, 180);
      return 'next';
    }

    if (lockOverlayMode === 'CONFIRM_PATTERN') {
      const matches =
        lockPendingPattern !== null &&
        lockPendingPattern.length === pattern.length &&
        lockPendingPattern.every((v, i) => v === pattern[i]);
      if (matches) {
        await onSaveAppLockPattern(pattern);
        setLockPendingPattern(null);
        window.setTimeout(() => {
          setLockErrorText(null);
          setLockOverlayMode(null);
        }, 220);
        return 'ok';
      }
      setLockErrorText("Patterns didn't match — try again");
      return 'error';
    }

    if (lockOverlayMode === 'VERIFY_TO_DISABLE') {
      const valid = await onVerifyAppLockPattern(pattern);
      if (valid) {
        onClearAppLockPattern();
        window.setTimeout(() => {
          setLockErrorText(null);
          setLockOverlayMode(null);
        }, 200);
        return 'ok';
      }
      setLockErrorText('Wrong pattern — try again');
      return 'error';
    }

    if (lockOverlayMode === 'VERIFY_TO_CHANGE') {
      const valid = await onVerifyAppLockPattern(pattern);
      if (valid) {
        setLockPendingPattern(null);
        window.setTimeout(() => {
          setLockErrorText(null);
          setLockOverlayMode('SET_PATTERN');
        }, 180);
        return 'next';
      }
      setLockErrorText('Wrong pattern — try again');
      return 'error';
    }

    return 'ok';
  };

  const accentStyle = { color: config.accentColor };
  const accentBgStyle = { backgroundColor: config.accentColor };

  return (
    <div className="flex flex-col items-center">
      {/* Immersive Full-Height Phone Shell (Zero top URL bar, zero < > arrows) */}
      <div className="relative flex h-[720px] w-full max-w-[390px] flex-col overflow-hidden rounded-[2.25rem] border border-slate-300 bg-[#F8FAFC] shadow-2xl shadow-slate-950/20 dark:border-slate-700/80 dark:bg-[#0B0F17] dark:shadow-black/60">
        {/* Minimal Status Bar */}
        <div className="flex h-7 shrink-0 items-center justify-between px-5 text-[11px] font-medium text-slate-600 tabular-nums dark:text-slate-400">
          <span>09:41</span>
          <div className="h-3.5 w-16 rounded-full bg-slate-900/90 dark:bg-black/80" aria-hidden="true" />
          <span>{activeTab.isIncognito ? 'Private' : '5G'}</span>
        </div>

        {/* Ultra-Slim Loading Progress Strip */}
        <div className="h-[3px] w-full shrink-0 bg-transparent">
          {activeTab.isLoading && (
            <div
              className="h-full transition-all duration-150"
              style={{ width: `${activeTab.progress}%`, backgroundColor: config.accentColor }}
            />
          )}
        </div>

        {/* Immersive Main Viewport */}
        <div className="relative flex-1 overflow-y-auto px-3.5 pb-4 pt-2 no-scrollbar">
          {!hasUrl ? (
            /* Grouped Account Spaces Home Screen (Horizontal scrollable rows + trailing + Add + Home-only tiny settings icon) */
            <div className="relative flex min-h-full flex-col justify-between gap-4">
              {/* Soft Ambient Wave Glow behind Header */}
              <div
                aria-hidden="true"
                className="pointer-events-none absolute -left-8 -right-8 -top-6 h-36 rounded-b-[45%] bg-gradient-to-br from-cyan-500/20 via-indigo-500/15 to-fuchsia-500/20 blur-2xl"
              />

              <div className="relative space-y-4">
                {/* Tiny Subtle Settings Gear Icon — Home Screen ONLY (auto-hides when any website/app opens) */}
                <button
                  type="button"
                  onClick={() => setSheet('settings')}
                  aria-label="Browser settings"
                  title="Settings"
                  className="absolute right-0.5 top-0 z-10 flex h-7 w-7 items-center justify-center rounded-full border border-slate-300/60 bg-white/75 text-slate-500 backdrop-blur-sm transition-colors hover:border-slate-400 hover:text-slate-900 dark:border-white/15 dark:bg-[#131A26]/80 dark:text-slate-400 dark:hover:border-white/30 dark:hover:text-white"
                >
                  <Settings className="h-3.5 w-3.5" />
                </button>

                {/* Compact Centered Brand Hero */}
                <div className="flex flex-col items-center pt-1.5 text-center">
                  <div className="h-11 w-11 overflow-hidden rounded-2xl shadow-lg shadow-cyan-950/30 ring-1 ring-white/15">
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
                        className="flex h-full w-full items-center justify-center font-display text-lg font-bold text-white"
                        style={accentBgStyle}
                      >
                        {(config.appName.trim()[0] || 'T').toUpperCase()}
                      </div>
                    )}
                  </div>
                  <h2 className="mt-1.5 font-display text-xl font-bold leading-tight tracking-tight text-slate-900 dark:text-white">
                    {config.appName.trim() || 'TurboBrowser'}
                  </h2>
                  <p className="mt-0.5 text-[10.5px] text-slate-500 dark:text-slate-400">
                    {activeTab.isIncognito ? 'Private session · No history' : 'Fast · Private · Ad-Free'}
                  </p>
                </div>

                {/* Folder-Tab Neon Grouped Account Rows (No per-row edit icon, single horizontal scroll row + always 1 empty + Add icon) */}
                <div className="space-y-3.5 pt-1">
                  {accountGroups.length === 0 ? (
                    <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-slate-300/70 bg-white/70 px-5 py-9 text-center dark:border-white/15 dark:bg-[#0E1523]/80">
                      <div className="flex h-11 w-11 items-center justify-center rounded-2xl bg-cyan-500/15 text-cyan-400">
                        <Plus className="h-5 w-5" />
                      </div>
                      <h3 className="mt-3 font-display text-sm font-bold text-slate-900 dark:text-white">
                        Clean Home — No tabs yet
                      </h3>
                      <p className="mt-1 max-w-[230px] text-[11px] leading-relaxed text-slate-500 dark:text-slate-400">
                        Create your own account tabs and add only the apps you use.
                      </p>
                      <button
                        type="button"
                        onClick={() => {
                          setSelectedManageGroupId('');
                          setShowNewGroupForm(true);
                          setConfirmClearAll(false);
                          setSheet('manageHome');
                        }}
                        style={accentBgStyle}
                        className="mt-4 inline-flex h-9 items-center gap-1.5 rounded-xl px-4 text-xs font-semibold text-white shadow-sm"
                      >
                        <Plus className="h-3.5 w-3.5" />
                        <span>Create Account Tab</span>
                      </button>
                      <button
                        type="button"
                        onClick={onRestoreDefaults}
                        className="mt-2.5 inline-flex items-center gap-1 text-[11px] font-medium text-slate-500 hover:text-slate-800 dark:text-slate-400 dark:hover:text-white"
                      >
                        <RotateCcw className="h-3 w-3" />
                        <span>Restore default tabs</span>
                      </button>
                    </div>
                  ) : accountGroups.map((group) => {
                    const otherGroup = accountGroups.find((g) => g.isOther || g.id === 'grp-other');
                    const groupSites = quickSites.filter((s) => {
                      if (s.groupId === group.id) return true;
                      if (!s.groupId && otherGroup && group.id === otherGroup.id) return true;
                      return false;
                    });
                    return (
                      <div key={group.id} className="relative">
                        {/* Folder Tab Header Pill on Top-Left (Clean unboxed name inside glowing folder ear) */}
                        <div className="flex items-end">
                          <div
                            style={{
                              borderColor: `${group.color}CC`,
                              boxShadow: `0 -2px 12px ${group.color}33`,
                            }}
                            className="relative z-10 -mb-[1px] inline-flex max-w-[68%] items-center rounded-t-[13px] border border-b-0 bg-[#111827] px-3.5 py-1 text-white dark:bg-[#0D1320]"
                          >
                            <span
                              aria-hidden="true"
                              className="mr-1.5 h-2 w-2 shrink-0 rounded-full"
                              style={{ backgroundColor: group.color }}
                            />
                            <span className="truncate text-[12px] font-semibold tracking-tight text-white">
                              {group.name}
                            </span>
                          </div>
                        </div>

                        {/* Glowing Card Shell with Single Horizontal Scroll Row */}
                        <div
                          style={{
                            borderColor: `${group.color}CC`,
                            boxShadow: `0 0 18px ${group.color}29, inset 0 1px 0 ${group.color}33`,
                          }}
                          className="relative overflow-hidden rounded-b-[18px] rounded-tr-[18px] border bg-[#0E1523]/95 px-2.5 py-2.5"
                        >
                          <div className="no-scrollbar flex flex-nowrap items-start gap-2 overflow-x-auto pb-0.5">
                            {groupSites.map((site) => (
                              <button
                                key={site.id}
                                type="button"
                                onClick={() => onOpenQuickSite(site)}
                                className="group flex w-[60px] shrink-0 flex-col items-center gap-1 rounded-xl p-0.5 transition-transform active:scale-95"
                              >
                                <div
                                  className="rounded-[15px] p-[1.5px]"
                                  style={{
                                    background: `linear-gradient(135deg, ${group.color}66, rgba(255,255,255,0.12))`,
                                  }}
                                >
                                  <SiteIcon
                                    name={site.name}
                                    url={site.url}
                                    fallbackColor={site.accent}
                                    className="h-[48px] w-[48px] rounded-[13.5px] transition-transform group-hover:-translate-y-0.5"
                                  />
                                </div>
                                <span className="w-full truncate text-center text-[10px] font-medium text-slate-200">
                                  {site.name}
                                </span>
                              </button>
                            ))}

                            {/* Always ONE Empty Dashed + Add Icon at End of Every Row */}
                            <button
                              type="button"
                              onClick={() => openAddSiteForGroup(group.id)}
                              aria-label={`Add app to ${group.name}`}
                              className="group flex w-[60px] shrink-0 flex-col items-center gap-1 rounded-xl p-0.5 transition-transform active:scale-95"
                            >
                              <div
                                style={{ borderColor: `${group.color}80` }}
                                className="flex h-[51px] w-[51px] items-center justify-center rounded-[15px] border border-dashed bg-white/[0.04] text-slate-300 transition-colors group-hover:bg-white/[0.09] group-hover:text-white"
                              >
                                <Plus className="h-5 w-5" />
                              </div>
                              <span className="w-full truncate text-center text-[10px] font-medium text-slate-400">
                                Add
                              </span>
                            </button>
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>

                {/* Recent Activity / Bookmarks Strip */}
                {(bookmarks.length > 0 || history.length > 0) && (
                  <div className="space-y-2 pt-1">
                    <div className="px-1 text-[11px] font-semibold tracking-wide text-slate-500 dark:text-slate-400">
                      {bookmarks.length > 0 ? 'Pinned Bookmarks' : 'Recently Visited'}
                    </div>
                    <div className="space-y-1.5">
                      {(bookmarks.length > 0 ? bookmarks : history).slice(0, 2).map((item) => (
                        <button
                          key={item.id}
                          type="button"
                          onClick={() => onNavigate(item.url)}
                          className="flex min-h-[46px] w-full items-center justify-between gap-2.5 rounded-2xl border border-slate-200 bg-white px-3 text-left transition-colors hover:bg-slate-50 dark:border-slate-800/80 dark:bg-[#131A26] dark:hover:bg-[#1B2434]"
                        >
                          <SiteIcon
                            name={item.title}
                            url={item.url}
                            fallbackColor={config.accentColor}
                            className="h-7.5 w-7.5 shrink-0 rounded-xl [&>svg]:h-4 [&>svg]:w-4 [&>span]:text-sm"
                          />
                          <div className="min-w-0 flex-1 pr-1">
                            <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                              {item.title}
                            </div>
                            <div className="truncate font-mono text-[10px] text-slate-500 dark:text-slate-400">
                              {getDisplayHost(item.url)}
                            </div>
                          </div>
                          <ChevronRight className="h-4 w-4 shrink-0 text-slate-400" />
                        </button>
                      ))}
                    </div>
                  </div>
                )}
              </div>

              {/* Quiet Shield Summary */}
              <div className="relative flex items-center justify-between border-t border-slate-200 px-1 pt-2.5 text-[10.5px] text-slate-500 dark:border-slate-800/80 dark:text-slate-400">
                <span>Shield {config.adBlockEnabled ? 'ON' : 'OFF'}</span>
                <span aria-hidden="true">·</span>
                <span>Pop-up {config.popupBlockEnabled ? 'ON' : 'OFF'}</span>
                <span aria-hidden="true">·</span>
                <span>BG Play {config.backgroundPlayEnabled ? 'ON' : 'OFF'}</span>
              </div>
            </div>
          ) : (
            /* Immersive Active Page View (Honest Android WebView Preview) */
            <div className="space-y-4 pt-1">
              <div className="flex items-center justify-between gap-2">
                <div className="flex min-w-0 items-center gap-2">
                  {/* Tiny Subtle Floating 3-Dot Site Menu — Top-Left, visible ONLY when a website/app is open */}
                  <button
                    type="button"
                    onClick={() => setSheet(sheet === 'menu' ? 'none' : 'menu')}
                    aria-label="Site options"
                    title="Site options"
                    className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-white/25 bg-[#0B0F17]/75 text-white shadow-sm backdrop-blur-sm transition-colors hover:bg-[#0B0F17]"
                  >
                    <MoreHorizontal className="h-4 w-4" />
                  </button>
                  <div className="flex min-w-0 items-center gap-1.5 text-xs text-slate-500 dark:text-slate-400">
                    <Globe className="h-3.5 w-3.5 shrink-0" />
                    <span className="truncate font-mono">{getDisplayHost(activeTab.url)}</span>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => onToggleBookmark(activeTab.title, activeTab.url)}
                  aria-label={isCurrentBookmarked ? 'Remove bookmark' : 'Save bookmark'}
                  className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-slate-200/70 text-slate-600 transition-colors hover:bg-slate-200 dark:bg-[#1B2434] dark:text-slate-300"
                >
                  <Star
                    className="h-4 w-4"
                    style={isCurrentBookmarked ? { color: config.accentColor, fill: config.accentColor } : undefined}
                  />
                </button>
              </div>

              {activeTab.openedFromTabTitle && (
                <div className="text-[11px] text-slate-500 dark:text-slate-400">
                  Opened in a new internal tab from{' '}
                  <span className="font-medium text-slate-800 dark:text-slate-200">
                    {activeTab.openedFromTabTitle}
                  </span>
                </div>
              )}

              <div className="rounded-3xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#131A26]">
                <div className="flex items-start justify-between gap-3">
                  <h3 className="font-display text-xl font-bold leading-snug text-slate-900 dark:text-white break-words">
                    {activeTab.title}
                  </h3>
                  <SiteIcon
                    name={deriveTitleFromUrl(activeTab.url)}
                    url={activeTab.url}
                    fallbackColor={config.accentColor}
                    className="h-10 w-10 shrink-0 rounded-xl [&>svg]:h-5 [&>svg]:w-5 [&>span]:text-base"
                  />
                </div>

                <p className="mt-3 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
                  वेब प्रीव्यू में iframe सुरक्षा के कारण लाइव साइट सीधे नहीं खुलती, पर आपके{' '}
                  <strong className="font-semibold text-slate-900 dark:text-slate-200">
                    {config.appName} APK
                  </strong>{' '}
                  में यह पूरी स्क्रीन पर असली Android{' '}
                  <code className="font-mono text-[11px]">WebView</code> के अंदर खुलती है।
                </p>

                <div className="mt-4 flex flex-wrap gap-2">
                  <a
                    href={activeTab.url}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex h-10 items-center gap-1.5 rounded-xl border border-slate-200 px-3.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800"
                  >
                    <ExternalLink className="h-3.5 w-3.5" />
                    <span>Open externally</span>
                  </a>
                </div>
              </div>

              <div className="rounded-3xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#131A26]">
                <h4 className="text-xs font-semibold text-slate-800 dark:text-slate-200">
                  Open links in new internal tab (no Chrome)
                </h4>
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
                      className="flex min-h-[46px] w-full items-center justify-between rounded-2xl bg-slate-50 px-3.5 text-left transition-colors hover:bg-slate-100 dark:bg-[#1B2434] dark:hover:bg-slate-800"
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
            </div>
          )}
        </div>

        {/* Full-Screen Android Recent-Apps Style Horizontal Tab Carousel */}
        {sheet === 'tabs' && (
          <div className="absolute inset-0 z-30 flex flex-col justify-between bg-[#0B0F17]/90 pb-4 pt-2 backdrop-blur-xl">
            <div
              ref={carouselRef}
              onScroll={handleCarouselScroll}
              className="no-scrollbar flex flex-1 snap-x snap-mandatory items-center gap-4 overflow-x-auto px-9 py-1"
            >
              {tabs.map((tab) => {
                const isActive = tab.id === activeTab.id;
                const isDraggingThis = dragTabId === tab.id;
                const isClosingThis = closingTabId === tab.id;
                const isSeparateProfile = !tab.isIncognito && Boolean(tab.profileId && tab.profileId !== 'default');
                const badgeColor = tab.isIncognito
                  ? '#7C3AED'
                  : isSeparateProfile
                    ? getProfileColor(tab.profileId)
                    : config.accentColor;
                const host = tab.url ? getDisplayHost(tab.url) : 'Speed Dial Home';
                const dragProgress = isDraggingThis ? Math.min(1, Math.max(0, -dragOffsetY / 240)) : 0;
                const cardOpacity = isClosingThis
                  ? 0
                  : isDraggingThis
                    ? Math.max(0.25, 1 - dragProgress * 0.72)
                    : isActive
                      ? 1
                      : 0.85;
                const cardScale = isClosingThis
                  ? 0.9
                  : isDraggingThis
                    ? 1 - dragProgress * 0.06
                    : isActive
                      ? 1
                      : 0.93;

                return (
                  <div
                    key={tab.id}
                    data-tab-card={tab.id}
                    onPointerDown={(e) => handleCardPointerDown(e, tab.id)}
                    onPointerMove={(e) => handleCardPointerMove(e, tab.id)}
                    onPointerUp={() => handleCardPointerUp(tab.id)}
                    onPointerCancel={handleCardPointerCancel}
                    style={{
                      transform: `translateY(${isDraggingThis || isClosingThis ? dragOffsetY : 0}px) scale(${cardScale})`,
                      opacity: cardOpacity,
                      transition: isDraggingThis && !isClosingThis ? 'none' : 'transform 190ms ease, opacity 190ms ease',
                    }}
                    className="flex h-full max-h-[540px] w-[278px] shrink-0 snap-center touch-pan-x flex-col select-none"
                  >
                    <div className="mb-2.5 flex items-center gap-2.5 px-1">
                      {tab.isIncognito ? (
                        <span
                          className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg text-xs font-bold text-white shadow-sm"
                          style={{ backgroundColor: badgeColor }}
                        >
                          <EyeOff className="h-3.5 w-3.5" />
                        </span>
                      ) : tab.url ? (
                        <SiteIcon
                          name={tab.title}
                          url={tab.url}
                          fallbackColor={badgeColor}
                          className="h-7 w-7 shrink-0 rounded-lg [&>svg]:h-4 [&>svg]:w-4 [&>span]:text-xs"
                        />
                      ) : (
                        <span
                          className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg text-xs font-bold text-white shadow-sm"
                          style={{ backgroundColor: badgeColor }}
                        >
                          {tab.title.trim().charAt(0).toUpperCase() || 'T'}
                        </span>
                      )}
                      <button
                        type="button"
                        onClick={() => {
                          if (suppressCardClickRef.current) {
                            suppressCardClickRef.current = false;
                            return;
                          }
                          onSwitchTab(tab.id);
                          setSheet('none');
                        }}
                        className="min-w-0 flex-1 truncate text-left text-sm font-semibold text-white"
                      >
                        {tab.isIncognito
                          ? `Private · ${tab.title}`
                          : !tab.isIncognito && tab.profileId && tab.profileId !== 'default' && tab.profileLabel
                            ? `${tab.profileLabel} · ${tab.title}`
                            : tab.title}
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

                    <button
                      type="button"
                      onClick={() => {
                        if (suppressCardClickRef.current) {
                          suppressCardClickRef.current = false;
                          return;
                        }
                        if (recentsLiveMode && tab.url) return;
                        onSwitchTab(tab.id);
                        setSheet('none');
                      }}
                      style={{
                        borderColor: isActive
                          ? badgeColor
                          : !tab.isIncognito && tab.profileId && tab.profileId !== 'default'
                            ? badgeColor
                            : 'rgba(148,163,184,0.28)',
                      }}
                      className="flex flex-1 flex-col overflow-hidden rounded-[24px] border-2 bg-[#131A26] text-left shadow-2xl shadow-black/50 transition-transform active:scale-[0.98]"
                    >
                      <div className="flex h-10 shrink-0 items-center gap-2 border-b border-slate-800 bg-[#0B0F17] px-3.5">
                        <Lock className="h-3 w-3 shrink-0 text-emerald-400" />
                        <span className="truncate font-mono text-[10.5px] text-slate-300">
                          {host}
                        </span>
                      </div>

                      {tab.url ? (
                        <div className="flex flex-1 flex-col justify-between p-4">
                          <div className="space-y-3">
                            <SiteIcon
                              name={deriveTitleFromUrl(tab.url)}
                              url={tab.url}
                              fallbackColor={badgeColor}
                              className="h-11 w-11 rounded-2xl [&>svg]:h-5 [&>svg]:w-5 [&>span]:text-lg"
                            />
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
                              <span>
                                {recentsLiveMode ? 'Live card active · Scroll/type inside' : 'Tap to switch instantly'}
                              </span>
                              <span className="font-mono">
                                {tab.isDesktopMode ? 'Desktop' : 'Mobile'}
                              </span>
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
                              <SiteIcon
                                key={s.id}
                                name={s.name}
                                url={s.url}
                                fallbackColor={s.accent}
                                className="h-9 w-full rounded-xl [&>svg]:h-4 [&>svg]:w-4 [&>span]:text-xs"
                              />
                            ))}
                          </div>
                        </div>
                      )}
                    </button>
                  </div>
                );
              })}
            </div>

            {/* Synchronized Center-Scrub Mini-Screen Filmstrip (Compact so many tabs fit at once) */}
            <div className="flex flex-col items-center">
              <div
                ref={miniStripRef}
                onScroll={(e) => {
                  const strip = e.currentTarget;
                  const centerX = strip.scrollLeft + strip.clientWidth / 2;
                  const buttons = strip.querySelectorAll<HTMLButtonElement>('[data-mini-tab]');
                  let closestId: string | null = null;
                  let bestDist = Infinity;
                  buttons.forEach((btn) => {
                    const mid = btn.offsetLeft + btn.offsetWidth / 2;
                    const dist = Math.abs(mid - centerX);
                    if (dist < bestDist) {
                      bestDist = dist;
                      closestId = btn.dataset.miniTab || null;
                    }
                  });
                  if (closestId && closestId !== focusedTabId) {
                    setFocusedTabId(closestId);
                    const bigEl = carouselRef.current?.querySelector<HTMLElement>(
                      `[data-tab-card="${closestId}"]`
                    );
                    bigEl?.scrollIntoView({ behavior: 'auto', inline: 'center', block: 'nearest' });
                  }
                }}
                className="no-scrollbar w-full snap-x snap-mandatory overflow-x-auto px-[calc(50%-18px)] py-1.5"
              >
                <div className="flex w-max items-center gap-1.5">
                  {tabs.map((tab) => {
                    const isFocused = tab.id === focusedTabId;
                    const isSeparateProfile = !tab.isIncognito && Boolean(tab.profileId && tab.profileId !== 'default');
                    const badgeColor = tab.isIncognito
                      ? '#7C3AED'
                      : isSeparateProfile
                        ? getProfileColor(tab.profileId)
                        : config.accentColor;

                    return (
                      <button
                        key={tab.id}
                        type="button"
                        data-mini-tab={tab.id}
                        onClick={() => handleMiniTabClick(tab.id)}
                        aria-label={`Jump to ${tab.title}`}
                        title={tab.title}
                        style={{
                          borderColor: isFocused ? badgeColor : 'rgba(148,163,184,0.3)',
                          boxShadow: isFocused ? `0 0 10px ${badgeColor}66` : undefined,
                        }}
                        className={`relative flex h-[52px] w-[36px] shrink-0 snap-center flex-col overflow-hidden rounded-[8px] border-2 bg-[#131A26] transition-all duration-150 ${
                          isFocused ? 'scale-110 opacity-100' : 'scale-90 opacity-55 hover:opacity-85'
                        }`}
                      >
                        <div className="h-1.5 w-full shrink-0 bg-[#0B0F17]" />
                        <div className="flex flex-1 flex-col items-center justify-center gap-0.5 p-0.5">
                          {tab.isIncognito ? (
                            <EyeOff className="h-3 w-3 text-violet-300" />
                          ) : tab.url ? (
                            <SiteIcon
                              name={deriveTitleFromUrl(tab.url)}
                              url={tab.url}
                              fallbackColor={badgeColor}
                              className="h-4 w-4 rounded [&>svg]:h-2.5 [&>svg]:w-2.5 [&>span]:text-[8px]"
                            />
                          ) : (
                            <div className="grid w-full grid-cols-2 gap-0.5 px-0.5">
                              <span className="h-1.5 rounded-[1.5px] bg-slate-600/70" />
                              <span className="h-1.5 rounded-[1.5px] bg-slate-600/50" />
                              <span className="h-1.5 rounded-[1.5px] bg-slate-600/50" />
                              <span className="h-1.5 rounded-[1.5px] bg-slate-600/70" />
                            </div>
                          )}
                          {tab.url && (
                            <div className="w-full space-y-0.5 px-0.5 pt-0.5">
                              <div className="h-[1.5px] w-full rounded bg-slate-700" />
                              <div className="h-[1.5px] w-2/3 rounded bg-slate-700/80" />
                            </div>
                          )}
                        </div>
                        {(tab.isIncognito || isSeparateProfile) && (
                          <span
                            aria-hidden="true"
                            style={{ backgroundColor: badgeColor }}
                            className="absolute right-0.5 top-0.5 h-1.5 w-1.5 rounded-full ring-1 ring-[#0B0F17]"
                          />
                        )}
                      </button>
                    );
                  })}
                </div>
              </div>
              <div
                aria-hidden="true"
                style={{ backgroundColor: config.accentColor }}
                className="mb-0.5 h-[3px] w-5 rounded-full opacity-85"
              />
            </div>

            <div className="flex items-center justify-between gap-2 px-3.5 pt-1">
              <label
                title="Live mode: interact directly inside cards without opening full-screen"
                className="flex h-10 w-9 shrink-0 cursor-pointer items-center justify-center rounded-full border border-slate-700/80 bg-[#131A26] hover:border-sky-400/60"
              >
                <input
                  type="checkbox"
                  checked={recentsLiveMode}
                  onChange={(e) => setRecentsLiveMode(e.target.checked)}
                  className="h-4 w-4 cursor-pointer rounded accent-sky-500"
                />
              </label>

              <button
                type="button"
                onClick={() => {
                  onCreateTab('', true);
                  setSheet('none');
                }}
                className="flex h-10 flex-1 items-center justify-center gap-1 rounded-full border border-violet-400/40 bg-violet-600/25 px-2 text-[11.5px] font-semibold text-violet-100 transition-colors hover:bg-violet-600/40"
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
                className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full border border-white/25 bg-white/20 text-white shadow-xl backdrop-blur-md transition-transform hover:scale-105 hover:bg-white/30 active:scale-95"
              >
                <X className="h-5 w-5" />
              </button>

              <button
                type="button"
                onClick={() => {
                  onCreateTab('', false);
                  setSheet('none');
                }}
                style={accentBgStyle}
                className="flex h-10 flex-1 items-center justify-center gap-1 rounded-full px-2 text-[11.5px] font-semibold text-white shadow-lg transition-transform hover:opacity-95 active:scale-95"
              >
                <Plus className="h-3.5 w-3.5" />
                <span>New</span>
              </button>

              <button
                type="button"
                onClick={() => setSheet('none')}
                className="flex h-10 flex-1 items-center justify-center rounded-full border border-white/20 bg-slate-800/90 px-2 text-[11.5px] font-semibold text-white transition-colors hover:bg-slate-700"
              >
                Done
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
              className="w-full flex-1 cursor-default"
              onClick={() => setSheet('none')}
            />
            <div className="max-h-[78%] overflow-y-auto rounded-t-3xl border-t border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-[#131A26]">
              <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-slate-300 dark:bg-slate-700" />

              {/* Minimal Site-Only Menu (Top-Left 3-Dot when website/app is open) */}
              {sheet === 'menu' && (
                <div className="space-y-2">
                  <div className="flex items-center justify-between px-1 pb-1">
                    <span className="truncate font-mono text-xs font-semibold text-slate-600 dark:text-slate-300">
                      {hasUrl ? getDisplayHost(activeTab.url) : config.appName}
                    </span>
                    <button
                      type="button"
                      onClick={() => setSheet('none')}
                      className="text-xs font-medium text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Close
                    </button>
                  </div>

                  <div className="grid grid-cols-4 gap-2 pb-1">
                    <button
                      type="button"
                      disabled={!canGoBack}
                      onClick={() => {
                        onBack();
                        setSheet('none');
                      }}
                      className="flex h-14 flex-col items-center justify-center gap-1 rounded-2xl bg-slate-100 text-[10.5px] font-medium text-slate-800 disabled:opacity-35 dark:bg-[#1B2434] dark:text-slate-100"
                    >
                      <ArrowLeft className="h-4 w-4" />
                      <span>Back</span>
                    </button>
                    <button
                      type="button"
                      disabled={!canGoForward}
                      onClick={() => {
                        onForward();
                        setSheet('none');
                      }}
                      className="flex h-14 flex-col items-center justify-center gap-1 rounded-2xl bg-slate-100 text-[10.5px] font-medium text-slate-800 disabled:opacity-35 dark:bg-[#1B2434] dark:text-slate-100"
                    >
                      <ArrowRight className="h-4 w-4" />
                      <span>Forward</span>
                    </button>
                    <button
                      type="button"
                      disabled={!hasUrl}
                      onClick={() => {
                        onReload();
                        setSheet('none');
                      }}
                      className="flex h-14 flex-col items-center justify-center gap-1 rounded-2xl bg-slate-100 text-[10.5px] font-medium text-slate-800 disabled:opacity-35 dark:bg-[#1B2434] dark:text-slate-100"
                    >
                      <RotateCw className="h-4 w-4" />
                      <span>Reload</span>
                    </button>
                    <button
                      type="button"
                      disabled={!hasUrl}
                      onClick={() => {
                        if (hasUrl) onToggleBookmark(activeTab.title, activeTab.url);
                        setSheet('none');
                      }}
                      className="flex h-14 flex-col items-center justify-center gap-1 rounded-2xl bg-slate-100 text-[10.5px] font-medium text-slate-800 disabled:opacity-35 dark:bg-[#1B2434] dark:text-slate-100"
                    >
                      <Star
                        className="h-4 w-4"
                        style={isCurrentBookmarked ? { color: config.accentColor, fill: config.accentColor } : undefined}
                      />
                      <span>{isCurrentBookmarked ? 'Saved' : 'Save'}</span>
                    </button>
                  </div>

                  <button
                    type="button"
                    onClick={() => {
                      onToggleDesktopTab();
                      setSheet('none');
                    }}
                    className="flex min-h-[46px] w-full items-center justify-between rounded-xl px-3 transition-colors hover:bg-slate-100 dark:hover:bg-[#1B2434]"
                  >
                    <span className="flex items-center gap-3 text-sm font-medium text-slate-800 dark:text-slate-100">
                      {activeTab.isDesktopMode ? (
                        <Smartphone className="h-4.5 w-4.5 text-slate-500 dark:text-slate-400" />
                      ) : (
                        <Monitor className="h-4.5 w-4.5 text-slate-500 dark:text-slate-400" />
                      )}
                      <span>{activeTab.isDesktopMode ? 'Switch to Mobile Site' : 'Desktop Site'}</span>
                    </span>
                    <span
                      className={`rounded-md px-2 py-0.5 text-[11px] font-semibold ${
                        activeTab.isDesktopMode
                          ? 'bg-emerald-500/15 text-emerald-500'
                          : 'bg-slate-200/80 text-slate-500 dark:bg-slate-800 dark:text-slate-400'
                      }`}
                    >
                      {activeTab.isDesktopMode ? 'ON' : 'OFF'}
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={() => setSheet('addSite')}
                    className="flex min-h-[46px] w-full items-center justify-between rounded-xl px-3 transition-colors hover:bg-slate-100 dark:hover:bg-[#1B2434]"
                  >
                    <span className="flex items-center gap-3 text-sm font-medium text-slate-800 dark:text-slate-100">
                      <Plus className="h-4.5 w-4.5 text-slate-500 dark:text-slate-400" />
                      <span>Add to Home Shortcut</span>
                    </span>
                  </button>

                  {hasUrl && (
                    <a
                      href={activeTab.url}
                      target="_blank"
                      rel="noreferrer"
                      onClick={() => setSheet('none')}
                      className="flex min-h-[46px] w-full items-center justify-between rounded-xl px-3 transition-colors hover:bg-slate-100 dark:hover:bg-[#1B2434]"
                    >
                      <span className="flex items-center gap-3 text-sm font-medium text-slate-800 dark:text-slate-100">
                        <ExternalLink className="h-4.5 w-4.5 text-slate-500 dark:text-slate-400" />
                        <span>Open Externally</span>
                      </span>
                    </a>
                  )}
                </div>
              )}

              {/* Full Browser Settings Hub (Tiny Gear Icon on Home Screen) */}
              {sheet === 'settings' && (
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between px-1 pb-1.5">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      {config.appName.trim() || 'TurboBrowser'} Settings
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('none')}
                      className="text-xs font-semibold text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Done
                    </button>
                  </div>

                  {[
                    {
                      icon: Settings,
                      label: 'Manage Spaces & Apps',
                      meta: `${accountGroups.length} tabs`,
                      action: () => {
                        setSelectedManageGroupId(accountGroups[0]?.id || '');
                        setShowNewGroupForm(accountGroups.length === 0);
                        setConfirmClearAll(false);
                        setEditingGroupId(null);
                        setEditingSiteId(null);
                        setSheet('manageHome');
                      },
                    },
                    {
                      icon: Plus,
                      label: 'New Tab',
                      meta: `${tabs.length} open`,
                      action: () => {
                        onCreateTab('', false);
                        setSheet('none');
                      },
                    },
                    {
                      icon: UserPlus,
                      label: 'New Separate Account Tab',
                      meta: 'Own cookies',
                      action: () => {
                        onCreateSeparateAccountTab();
                        setSheet('none');
                      },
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
                      icon: Lock,
                      label: 'App Lock (Pattern)',
                      meta: appLockEnabled ? 'ON' : 'OFF',
                      action: () => {
                        if (appLockEnabled) {
                          setSheet('appLockMenu');
                        } else {
                          setSheet('none');
                          setLockPendingPattern(null);
                          setLockErrorText(null);
                          setLockOverlayMode('SET_PATTERN');
                        }
                      },
                    },
                    {
                      icon: ShieldCheck,
                      label: 'Lock Other Apps',
                      meta:
                        extAppLockEnabled && lockedAppIds.length > 0
                          ? `${lockedAppIds.length} ON`
                          : lockedAppIds.length > 0
                            ? `${lockedAppIds.length} saved`
                            : 'OFF',
                      action: () => setSheet('extAppLock'),
                    },
                    {
                      icon: Plus,
                      label: 'Add Website Shortcut',
                      meta: 'Speed Dial',
                      action: () => setSheet('addSite'),
                    },
                  ].map((item) => {
                    const Icon = item.icon;
                    return (
                      <button
                        key={item.label}
                        type="button"
                        onClick={item.action}
                        className="flex min-h-[44px] w-full items-center justify-between rounded-xl px-3 transition-colors hover:bg-slate-100 dark:hover:bg-[#1B2434]"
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
                      onClick={() => setSheet('settings')}
                      className="text-xs font-medium text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    >
                      Back
                    </button>
                  </div>
                  {bookmarks.length === 0 ? (
                    <p className="py-8 text-center text-xs text-slate-500 dark:text-slate-400">
                      No bookmarks saved yet. Open a site and tap Save in the menu.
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
                        onClick={() => setSheet('settings')}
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
                      Add App Shortcut
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('none')}
                      className="text-xs font-medium text-slate-500"
                    >
                      Cancel
                    </button>
                  </div>
                  <select
                    aria-label="Account group"
                    value={newSiteGroupId || accountGroups[0]?.id || ''}
                    onChange={(e) => setNewSiteGroupId(e.target.value)}
                    className="h-10 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 text-xs font-medium text-slate-900 outline-none dark:border-slate-700 dark:bg-[#1B2434] dark:text-white"
                  >
                    {accountGroups.map((grp) => (
                      <option key={grp.id} value={grp.id}>
                        {grp.name} {grp.isOther ? '(General)' : '(Own Google login)'}
                      </option>
                    ))}
                  </select>
                  <input
                    type="text"
                    required
                    value={newSiteName}
                    onChange={(e) => setNewSiteName(e.target.value)}
                    placeholder="App name (e.g. Gmail, GitHub)"
                    className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 text-sm text-slate-900 outline-none dark:border-slate-700 dark:bg-[#1B2434] dark:text-white"
                  />
                  <input
                    type="text"
                    required
                    value={newSiteUrl}
                    onChange={(e) => setNewSiteUrl(e.target.value)}
                    placeholder="URL (e.g. mail.google.com)"
                    className="h-11 w-full rounded-xl border border-slate-200 bg-slate-50 px-3 font-mono text-xs text-slate-900 outline-none dark:border-slate-700 dark:bg-[#1B2434] dark:text-white"
                  />
                  <button
                    type="submit"
                    style={accentBgStyle}
                    className="h-11 w-full rounded-xl text-sm font-semibold text-white"
                  >
                    Add to Space
                  </button>
                </form>
              )}

              {sheet === 'manageHome' && (() => {
                const selectedGroup =
                  accountGroups.find((g) => g.id === selectedManageGroupId) || accountGroups[0] || null;
                const selectedGroupSites = selectedGroup
                  ? quickSites.filter((s) => s.groupId === selectedGroup.id)
                  : [];
                const isEditingSelected = selectedGroup && editingGroupId === selectedGroup.id;

                return (
                  <div className="space-y-3">
                    <div className="flex items-center justify-between">
                      <div>
                        <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                          Manage Spaces &amp; Apps
                        </h3>
                        <p className="text-[10.5px] text-slate-500 dark:text-slate-400">
                          Select a tab first to edit or reorder its apps
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => {
                          setConfirmClearAll(false);
                          setSheet('none');
                        }}
                        className="rounded-lg px-2.5 py-1 text-xs font-semibold text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                      >
                        Done
                      </button>
                    </div>

                    {/* Step 1: Select Which Account Tab (or Other) to Manage */}
                    <div className="space-y-1.5">
                      <div className="text-[10.5px] font-semibold uppercase tracking-wider text-slate-400">
                        1. Choose Tab
                      </div>
                      <div className="no-scrollbar flex flex-nowrap items-center gap-1.5 overflow-x-auto pb-0.5">
                        {accountGroups.map((grp) => {
                          const active = selectedGroup?.id === grp.id && !showNewGroupForm;
                          return (
                            <button
                              key={grp.id}
                              type="button"
                              onClick={() => {
                                setSelectedManageGroupId(grp.id);
                                setShowNewGroupForm(false);
                                setEditingGroupId(null);
                                setEditingSiteId(null);
                              }}
                              style={
                                active
                                  ? {
                                      borderColor: `${grp.color}CC`,
                                      backgroundColor: `${grp.color}22`,
                                    }
                                  : undefined
                              }
                              className={`inline-flex h-8 shrink-0 items-center gap-1.5 rounded-full border px-3 text-[11.5px] font-semibold transition-colors ${
                                active
                                  ? 'text-slate-900 dark:text-white'
                                  : 'border-slate-200 bg-slate-50 text-slate-600 hover:bg-slate-100 dark:border-slate-700 dark:bg-[#0B0F17] dark:text-slate-300 dark:hover:bg-slate-800'
                              }`}
                            >
                              <span
                                aria-hidden="true"
                                className="h-2 w-2 rounded-full"
                                style={{ backgroundColor: grp.color }}
                              />
                              <span className="max-w-[110px] truncate">{grp.name}</span>
                            </button>
                          );
                        })}
                        <button
                          type="button"
                          onClick={() => {
                            setShowNewGroupForm((prev) => !prev);
                            setEditingGroupId(null);
                            setEditingSiteId(null);
                          }}
                          className={`inline-flex h-8 shrink-0 items-center gap-1 rounded-full border border-dashed px-3 text-[11.5px] font-semibold transition-colors ${
                            showNewGroupForm
                              ? 'border-cyan-500 bg-cyan-500/15 text-cyan-600 dark:text-cyan-300'
                              : 'border-slate-300 text-slate-500 hover:text-slate-900 dark:border-slate-600 dark:text-slate-300 dark:hover:text-white'
                          }`}
                        >
                          <Plus className="h-3.5 w-3.5" />
                          <span>New</span>
                        </button>
                      </div>
                    </div>

                    {/* New Account Tab Inline Form */}
                    {(showNewGroupForm || accountGroups.length === 0) && (
                      <form
                        onSubmit={handleAddGroupSubmit}
                        className="space-y-2.5 rounded-2xl border border-slate-200 bg-slate-50 p-3 dark:border-slate-800 dark:bg-[#0B0F17]"
                      >
                        <div className="text-[11px] font-semibold text-slate-700 dark:text-slate-200">
                          Create Account / Gmail Tab
                        </div>
                        <div className="flex gap-2">
                          <input
                            type="text"
                            value={newGroupName}
                            onChange={(e) => setNewGroupName(e.target.value)}
                            placeholder="e.g. Work Gmail, Personal, Other"
                            className="h-9 min-w-0 flex-1 rounded-lg border border-slate-200 bg-white px-2.5 text-xs text-slate-900 outline-none dark:border-slate-700 dark:bg-[#131A26] dark:text-white"
                          />
                          <button
                            type="submit"
                            style={accentBgStyle}
                            className="h-9 shrink-0 rounded-lg px-3 text-xs font-semibold text-white"
                          >
                            Add Tab
                          </button>
                        </div>
                        <div className="flex items-center gap-1.5">
                          {GROUP_COLOR_SWATCHES.map((sw) => (
                            <button
                              key={sw.value}
                              type="button"
                              aria-label={sw.name}
                              onClick={() => setNewGroupColor(sw.value)}
                              style={{ backgroundColor: sw.value }}
                              className={`h-5 w-5 rounded-full transition-transform ${
                                newGroupColor === sw.value
                                  ? 'scale-110 ring-2 ring-slate-900 ring-offset-1 dark:ring-white dark:ring-offset-[#0B0F17]'
                                  : ''
                              }`}
                            />
                          ))}
                        </div>
                      </form>
                    )}

                    {/* Step 2: Manage & Reorder ONLY Selected Tab */}
                    {selectedGroup && !showNewGroupForm && (
                      <div className="space-y-2.5">
                        <div
                          style={{ borderColor: `${selectedGroup.color}80` }}
                          className="rounded-2xl border bg-slate-50 p-2.5 dark:bg-[#111827]"
                        >
                          {isEditingSelected ? (
                            <div className="space-y-2">
                              <input
                                type="text"
                                value={editGroupName}
                                onChange={(e) => setEditGroupName(e.target.value)}
                                className="h-8.5 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-xs text-slate-900 outline-none dark:border-slate-600 dark:bg-[#0B0F17] dark:text-white"
                              />
                              <div className="flex items-center justify-between gap-2">
                                <div className="flex items-center gap-1.5">
                                  {GROUP_COLOR_SWATCHES.map((sw) => (
                                    <button
                                      key={sw.value}
                                      type="button"
                                      onClick={() => setEditGroupColor(sw.value)}
                                      style={{ backgroundColor: sw.value }}
                                      className={`h-5 w-5 rounded-full ${
                                        editGroupColor === sw.value ? 'ring-2 ring-white' : ''
                                      }`}
                                    />
                                  ))}
                                </div>
                                <div className="flex items-center gap-1">
                                  <button
                                    type="button"
                                    onClick={() => setEditingGroupId(null)}
                                    className="h-7 rounded-lg px-2 text-[11px] font-medium text-slate-500 dark:text-slate-400"
                                  >
                                    Cancel
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      if (editGroupName.trim()) {
                                        onUpdateGroup(selectedGroup.id, {
                                          name: editGroupName.trim(),
                                          color: editGroupColor,
                                        });
                                      }
                                      setEditingGroupId(null);
                                    }}
                                    className="inline-flex h-7 items-center gap-1 rounded-lg bg-emerald-500 px-2.5 text-[11px] font-semibold text-white"
                                  >
                                    <Check className="h-3 w-3" />
                                    <span>Save</span>
                                  </button>
                                </div>
                              </div>
                            </div>
                          ) : (
                            <div className="flex items-center justify-between gap-2">
                              <div className="flex min-w-0 items-center gap-2.5">
                                <span
                                  aria-hidden="true"
                                  className="h-3 w-3 shrink-0 rounded-full"
                                  style={{ backgroundColor: selectedGroup.color }}
                                />
                                <div className="min-w-0">
                                  <div className="truncate text-xs font-bold text-slate-900 dark:text-white">
                                    {selectedGroup.name}
                                  </div>
                                  <div className="text-[10px] text-slate-500 dark:text-slate-400">
                                    {selectedGroupSites.length} app
                                    {selectedGroupSites.length === 1 ? '' : 's'} ·{' '}
                                    {selectedGroup.isOther ? 'General' : 'Separate login'}
                                  </div>
                                </div>
                              </div>
                              <div className="flex shrink-0 items-center gap-1">
                                <button
                                  type="button"
                                  aria-label={`Edit ${selectedGroup.name}`}
                                  onClick={() => {
                                    setEditingGroupId(selectedGroup.id);
                                    setEditGroupName(selectedGroup.name);
                                    setEditGroupColor(selectedGroup.color);
                                  }}
                                  className="flex h-7.5 w-7.5 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-200 dark:text-slate-300 dark:hover:bg-slate-700"
                                >
                                  <Pencil className="h-3.5 w-3.5" />
                                </button>
                                <button
                                  type="button"
                                  aria-label={`Delete ${selectedGroup.name}`}
                                  onClick={() => onDeleteGroup(selectedGroup.id)}
                                  className="flex h-7.5 w-7.5 items-center justify-center rounded-lg text-slate-400 hover:bg-red-500/15 hover:text-red-500"
                                >
                                  <Trash2 className="h-3.5 w-3.5" />
                                </button>
                              </div>
                            </div>
                          )}
                        </div>

                        <div className="flex items-center justify-between px-0.5">
                          <span className="text-[10.5px] font-semibold uppercase tracking-wider text-slate-400">
                            2. Apps Order (Left ↔ Right)
                          </span>
                          <span className="text-[10px] text-slate-400">Use ↑ / ↓ to move</span>
                        </div>

                        {selectedGroupSites.length === 0 ? (
                          <div className="rounded-xl border border-dashed border-slate-300/70 px-3 py-5 text-center text-[11px] text-slate-500 dark:border-slate-700 dark:text-slate-400">
                            No apps inside {selectedGroup.name} yet.
                          </div>
                        ) : (
                          <div className="space-y-1.5">
                            {selectedGroupSites.map((site, idx) => {
                              const isEditing = editingSiteId === site.id;
                              const isFirst = idx === 0;
                              const isLast = idx === selectedGroupSites.length - 1;
                              return (
                                <div
                                  key={site.id}
                                  className="rounded-xl border border-slate-200 bg-slate-50 p-2 dark:border-slate-800 dark:bg-[#1B2434]"
                                >
                                  {isEditing ? (
                                    <div className="space-y-2">
                                      <input
                                        type="text"
                                        value={editSiteName}
                                        onChange={(e) => setEditSiteName(e.target.value)}
                                        placeholder="App name"
                                        className="h-8.5 w-full rounded-lg border border-slate-300 bg-white px-2.5 text-xs text-slate-900 outline-none dark:border-slate-600 dark:bg-[#0B0F17] dark:text-white"
                                      />
                                      <input
                                        type="text"
                                        value={editSiteUrl}
                                        onChange={(e) => setEditSiteUrl(e.target.value)}
                                        placeholder="URL"
                                        className="h-8.5 w-full rounded-lg border border-slate-300 bg-white px-2.5 font-mono text-[11px] text-slate-900 outline-none dark:border-slate-600 dark:bg-[#0B0F17] dark:text-white"
                                      />
                                      <div className="flex items-center gap-2">
                                        <select
                                          value={editSiteGroupId}
                                          onChange={(e) => setEditSiteGroupId(e.target.value)}
                                          className="h-8 flex-1 rounded-lg border border-slate-300 bg-white px-2 text-[11px] text-slate-900 outline-none dark:border-slate-600 dark:bg-[#0B0F17] dark:text-white"
                                        >
                                          {accountGroups.map((g) => (
                                            <option key={g.id} value={g.id}>
                                              {g.name}
                                            </option>
                                          ))}
                                        </select>
                                        <button
                                          type="button"
                                          onClick={() => {
                                            onUpdateSite(site.id, {
                                              name: editSiteName,
                                              url: editSiteUrl,
                                              groupId: editSiteGroupId,
                                            });
                                            setEditingSiteId(null);
                                          }}
                                          className="inline-flex h-8 items-center gap-1 rounded-lg bg-emerald-500 px-2.5 text-[11px] font-semibold text-white"
                                        >
                                          <Check className="h-3 w-3" />
                                          <span>Save</span>
                                        </button>
                                      </div>
                                    </div>
                                  ) : (
                                    <div className="flex items-center justify-between gap-2">
                                      <div className="flex min-w-0 items-center gap-2">
                                        <span className="w-4 shrink-0 text-center text-[10px] font-semibold text-slate-400">
                                          {idx + 1}
                                        </span>
                                        <SiteIcon
                                          name={site.name}
                                          url={site.url}
                                          fallbackColor={site.accent}
                                          className="h-7.5 w-7.5 shrink-0 rounded-lg [&>svg]:h-4 [&>svg]:w-4 [&>span]:text-xs"
                                        />
                                        <div className="min-w-0">
                                          <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                                            {site.name}
                                          </div>
                                          <div className="truncate text-[10px] text-slate-500 dark:text-slate-400">
                                            {getDisplayHost(site.url)}
                                          </div>
                                        </div>
                                      </div>
                                      <div className="flex shrink-0 items-center gap-0.5">
                                        <button
                                          type="button"
                                          disabled={isFirst}
                                          aria-label={`Move ${site.name} earlier`}
                                          title="Move earlier (left)"
                                          onClick={() => onMoveSiteInGroup(selectedGroup.id, site.id, 'left')}
                                          className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-200 disabled:opacity-30 dark:text-slate-300 dark:hover:bg-slate-700"
                                        >
                                          <ArrowUp className="h-3.5 w-3.5" />
                                        </button>
                                        <button
                                          type="button"
                                          disabled={isLast}
                                          aria-label={`Move ${site.name} later`}
                                          title="Move later (right)"
                                          onClick={() => onMoveSiteInGroup(selectedGroup.id, site.id, 'right')}
                                          className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-200 disabled:opacity-30 dark:text-slate-300 dark:hover:bg-slate-700"
                                        >
                                          <ArrowDown className="h-3.5 w-3.5" />
                                        </button>
                                        <button
                                          type="button"
                                          aria-label={`Edit ${site.name}`}
                                          onClick={() => {
                                            setEditingSiteId(site.id);
                                            setEditSiteName(site.name);
                                            setEditSiteUrl(site.url);
                                            setEditSiteGroupId(site.groupId || selectedGroup.id);
                                          }}
                                          className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-200 dark:text-slate-300 dark:hover:bg-slate-700"
                                        >
                                          <Pencil className="h-3 w-3" />
                                        </button>
                                        <button
                                          type="button"
                                          aria-label={`Delete ${site.name}`}
                                          onClick={() => onRemoveSite(site.id)}
                                          className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-400 hover:bg-red-500/15 hover:text-red-500"
                                        >
                                          <Trash2 className="h-3 w-3" />
                                        </button>
                                      </div>
                                    </div>
                                  )}
                                </div>
                              );
                            })}
                          </div>
                        )}

                        <button
                          type="button"
                          onClick={() => openAddSiteForGroup(selectedGroup.id)}
                          style={accentBgStyle}
                          className="flex h-9 w-full items-center justify-center gap-1.5 rounded-xl text-xs font-semibold text-white"
                        >
                          <Plus className="h-3.5 w-3.5" />
                          <span>Add App to {selectedGroup.name}</span>
                        </button>
                      </div>
                    )}

                    {/* Clean Home / Restore Defaults Footer */}
                    <div className="border-t border-slate-200 pt-2.5 dark:border-slate-800">
                      {confirmClearAll ? (
                        <div className="flex items-center justify-between gap-2 rounded-xl border border-red-500/30 bg-red-500/10 px-3 py-2">
                          <span className="text-[11px] font-semibold text-red-500">
                            Remove all tabs &amp; apps?
                          </span>
                          <div className="flex items-center gap-1.5">
                            <button
                              type="button"
                              onClick={() => setConfirmClearAll(false)}
                              className="h-7 rounded-lg px-2 text-[11px] font-semibold text-slate-600 dark:text-slate-300"
                            >
                              Cancel
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                onClearAllDefaults();
                                setConfirmClearAll(false);
                                setShowNewGroupForm(true);
                              }}
                              className="h-7 rounded-lg bg-red-500 px-2.5 text-[11px] font-semibold text-white"
                            >
                              Clear All
                            </button>
                          </div>
                        </div>
                      ) : (
                        <div className="grid grid-cols-2 gap-2">
                          <button
                            type="button"
                            disabled={accountGroups.length === 0 && quickSites.length === 0}
                            onClick={() => setConfirmClearAll(true)}
                            className="flex h-9 items-center justify-center gap-1.5 rounded-xl border border-red-500/25 bg-red-500/10 text-[11.5px] font-semibold text-red-500 transition-colors hover:bg-red-500/20 disabled:opacity-40"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                            <span>Clear All Defaults</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              onRestoreDefaults();
                              setShowNewGroupForm(false);
                            }}
                            className="flex h-9 items-center justify-center gap-1.5 rounded-xl border border-slate-200 bg-slate-100 text-[11.5px] font-semibold text-slate-700 transition-colors hover:bg-slate-200 dark:border-slate-700 dark:bg-[#1B2434] dark:text-slate-200 dark:hover:bg-slate-700"
                          >
                            <RotateCcw className="h-3.5 w-3.5" />
                            <span>Restore Defaults</span>
                          </button>
                        </div>
                      )}
                    </div>
                  </div>
                );
              })()}

              {sheet === 'appLockMenu' && (
                <div className="space-y-2.5">
                  <div className="flex items-center justify-between pb-1">
                    <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                      App Lock (Pattern)
                    </h3>
                    <button
                      type="button"
                      onClick={() => setSheet('settings')}
                      className="text-xs font-medium text-slate-500"
                    >
                      Back
                    </button>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      setSheet('none');
                      setLockErrorText(null);
                      setLockOverlayMode('VERIFY_TO_DISABLE');
                    }}
                    className="flex h-11 w-full items-center justify-center rounded-xl bg-red-500/12 text-sm font-semibold text-red-500 transition-colors hover:bg-red-500/20"
                  >
                    Turn OFF Pattern Lock
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setSheet('none');
                      setLockErrorText(null);
                      setLockOverlayMode('VERIFY_TO_CHANGE');
                    }}
                    className="flex h-11 w-full items-center justify-center rounded-xl bg-slate-100 text-sm font-semibold text-slate-800 transition-colors hover:bg-slate-200 dark:bg-[#1B2434] dark:text-white dark:hover:bg-slate-800"
                  >
                    Change Pattern
                  </button>
                </div>
              )}

              {sheet === 'extAppLock' && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between">
                    <div>
                      <h3 className="font-display text-sm font-bold text-slate-900 dark:text-white">
                        Lock Other Apps
                      </h3>
                      <p className="text-[11px] text-slate-500 dark:text-slate-400">
                        {lockedAppIds.length === 0
                          ? 'Select apps & allow phone permissions'
                          : `${lockedAppIds.length} app${lockedAppIds.length === 1 ? '' : 's'} selected`}
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={() => setSheet('settings')}
                      className="text-xs font-medium text-slate-500"
                    >
                      Back
                    </button>
                  </div>

                  <button
                    type="button"
                    onClick={() => {
                      const ok = onToggleExtAppLock();
                      if (!ok) {
                        setSheet('none');
                        setLockPendingPattern(null);
                        setLockErrorText(null);
                        setLockOverlayMode('SET_PATTERN');
                      }
                    }}
                    className="flex w-full items-center justify-between rounded-2xl border border-slate-200 bg-slate-50 px-3.5 py-3 text-left dark:border-slate-700 dark:bg-[#1B2434]"
                  >
                    <div>
                      <div className="text-xs font-semibold text-slate-900 dark:text-white">
                        Protect Selected Apps
                      </div>
                      <div className="text-[10.5px] text-slate-500 dark:text-slate-400">
                        Uses your same 3×3 pattern lock
                      </div>
                    </div>
                    <span
                      className={`rounded-full px-2.5 py-1 text-[10.5px] font-bold ${
                        extAppLockEnabled
                          ? 'bg-emerald-500/20 text-emerald-500'
                          : 'bg-slate-200 text-slate-600 dark:bg-slate-700 dark:text-slate-300'
                      }`}
                    >
                      {extAppLockEnabled ? 'ON' : 'OFF'}
                    </span>
                  </button>

                  <div className="space-y-1.5">
                    <div className="px-0.5 text-[10.5px] font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
                      Phone Permissions (auto-opens Settings in APK)
                    </div>
                    {[
                      { title: '1. Usage Access', desc: 'Detects when Instagram / WA opens', tag: 'Allow →' },
                      { title: '2. Display Over Other Apps', desc: 'Shows 3×3 pattern over locked app', tag: 'Allow →' },
                      { title: '3. Battery (Unrestricted)', desc: 'Optional · Prevents background stop', tag: 'Open →' },
                    ].map((perm) => (
                      <div
                        key={perm.title}
                        className="flex items-center justify-between gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2.5 dark:border-slate-800 dark:bg-[#1B2434]"
                      >
                        <div className="min-w-0">
                          <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                            {perm.title}
                          </div>
                          <div className="truncate text-[10.5px] text-slate-500 dark:text-slate-400">
                            {perm.desc}
                          </div>
                        </div>
                        <span className="shrink-0 rounded-lg bg-amber-500/15 px-2 py-1 text-[10px] font-semibold text-amber-500">
                          {perm.tag}
                        </span>
                      </div>
                    ))}
                  </div>

                  <div className="space-y-2">
                    <input
                      type="text"
                      value={extAppFilter}
                      onChange={(e) => setExtAppFilter(e.target.value)}
                      placeholder="Search apps (Instagram, WhatsApp...)"
                      className="h-9 w-full rounded-xl bg-slate-100 px-3 text-xs text-slate-900 outline-none dark:bg-[#1B2434] dark:text-white"
                    />
                    <div className="space-y-1.5">
                      {PREVIEW_INSTALLED_APPS.filter((a) =>
                        a.name.toLowerCase().includes(extAppFilter.trim().toLowerCase())
                      ).map((app) => {
                        const locked = lockedAppIds.includes(app.id);
                        return (
                          <button
                            key={app.id}
                            type="button"
                            onClick={() => onToggleLockedAppId(app.id)}
                            className={`flex w-full items-center justify-between rounded-xl border px-3 py-2 text-left transition-colors ${
                              locked
                                ? 'border-blue-500/60 bg-blue-500/10'
                                : 'border-slate-200 bg-slate-50 dark:border-slate-800 dark:bg-[#1B2434]'
                            }`}
                          >
                            <div className="flex min-w-0 items-center gap-2.5">
                              <span
                                style={{ backgroundColor: app.color }}
                                className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl text-xs font-bold text-white"
                              >
                                {app.name[0]}
                              </span>
                              <div className="min-w-0">
                                <div className="truncate text-xs font-semibold text-slate-900 dark:text-white">
                                  {app.name}
                                </div>
                                <div className="truncate font-mono text-[10px] text-slate-500 dark:text-slate-400">
                                  {app.id}
                                </div>
                              </div>
                            </div>
                            <span
                              className={`shrink-0 rounded-full px-2.5 py-0.5 text-[10px] font-bold ${
                                locked
                                  ? 'bg-blue-500 text-white'
                                  : 'bg-slate-200 text-slate-600 dark:bg-slate-700 dark:text-slate-300'
                              }`}
                            >
                              {locked ? 'Locked' : 'Off'}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        {/* Full-Screen 3x3 Pattern Lock Overlay inside Phone Shell */}
        {lockOverlayMode && (
          <PatternLockModal
            mode={lockOverlayMode}
            accentColor={config.accentColor}
            errorText={lockErrorText}
            onComplete={handlePatternComplete}
            onRetrySet={() => {
              setLockPendingPattern(null);
              setLockErrorText(null);
              setLockOverlayMode('SET_PATTERN');
            }}
            onCancel={
              lockOverlayMode !== 'UNLOCK'
                ? () => {
                    setLockPendingPattern(null);
                    setLockErrorText(null);
                    setLockOverlayMode(null);
                  }
                : undefined
            }
          />
        )}

        {/* Floating Minimal Bottom Omnibox Dock (NO < > Back/Forward arrows!) */}
        <div
          onPointerDown={handleDockPointerDown}
          onPointerMove={handleDockPointerMove}
          onPointerUp={handleDockPointerUp}
          onPointerLeave={() => {
            dockDownPosRef.current = null;
            clearHoldTimer();
          }}
          onPointerCancel={() => {
            dockDownPosRef.current = null;
            clearHoldTimer();
          }}
          onContextMenu={(e) => e.preventDefault()}
          onClickCapture={handleDockClickCapture}
          className="relative shrink-0 touch-none select-none px-3 pb-3 pt-1.5 [-webkit-touch-callout:none]"
        >
          <div
            className={`relative flex h-14 items-center gap-1.5 overflow-hidden rounded-[26px] border px-2 shadow-lg transition-colors ${
              activeTab.isIncognito
                ? 'border-violet-500/40 bg-violet-950 text-white shadow-black/40'
                : 'border-slate-200 bg-white text-slate-900 shadow-slate-900/10 dark:border-slate-700/80 dark:bg-[#131A26] dark:text-slate-100 dark:shadow-black/50'
            }`}
          >
            {/* Slim charging progress bar across top edge of dock during 0.25s hold */}
            <div
              className="pointer-events-none absolute left-4 right-4 top-0 h-[3px] origin-left rounded-full"
              style={{
                backgroundColor: config.accentColor,
                opacity: showHoldIndicator ? 1 : 0,
                transform: showHoldIndicator ? 'scaleX(1)' : 'scaleX(0)',
                transition: showHoldIndicator ? 'transform 190ms linear' : 'none',
              }}
            />

            {/* Tap Tabs Counter (Left · Hold anywhere on bar 0.25s also opens tabs) */}
            <button
              type="button"
              onClick={() => setSheet((prev) => (prev === 'tabs' ? 'none' : 'tabs'))}
              aria-label={`Open tabs switcher, ${tabs.length} open`}
              title="Tap for tabs · Hold anywhere on bar 0.25s"
              className={`flex h-10 w-9 shrink-0 items-center justify-center rounded-full transition-transform hover:bg-slate-100 dark:hover:bg-slate-800 ${
                isHoldingTabs && showHoldIndicator ? 'scale-95' : 'scale-100'
              }`}
            >
              <span
                style={
                  isHoldingTabs && showHoldIndicator
                    ? { borderColor: config.accentColor, color: config.accentColor }
                    : undefined
                }
                className="flex h-6 w-6 items-center justify-center rounded-lg border-2 border-slate-700 text-[10.5px] font-bold text-slate-800 tabular-nums transition-colors dark:border-slate-200 dark:text-slate-100"
              >
                {tabs.length}
              </span>
            </button>

            {/* Unified Thumb-Zone URL / Search Input */}
            <form onSubmit={handleAddressSubmit} className="min-w-0 flex-1">
              <div
                className={`flex h-10 items-center gap-2 rounded-[20px] px-3 transition-colors ${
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
                  ref={addressInputRef}
                  type="text"
                  value={isEditingAddress ? addressDraft : hasUrl ? getDisplayHost(activeTab.url) : ''}
                  onPointerDown={(e) => {
                    if (!isEditingAddress) {
                      e.preventDefault();
                    }
                  }}
                  onFocus={() => {
                    setIsEditingAddress(true);
                    setAddressDraft(activeTab.url);
                  }}
                  onBlur={() => setIsEditingAddress(false)}
                  onChange={(e) => setAddressDraft(e.target.value)}
                  placeholder={`Search ${SEARCH_ENGINES[config.searchEngine].name} or URL`}
                  aria-label="Address bar"
                  className="w-full min-w-0 bg-transparent font-mono text-[12px] outline-none placeholder:font-sans placeholder:text-slate-400 dark:placeholder:text-slate-500"
                />
                {hasUrl && (
                  <button
                    type="button"
                    onMouseDown={(e) => e.preventDefault()}
                    onClick={onReload}
                    aria-label="Refresh page"
                    className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-slate-500 hover:bg-slate-200 dark:text-slate-300 dark:hover:bg-slate-700"
                  >
                    <RotateCw className={`h-3.5 w-3.5 ${activeTab.isLoading ? 'animate-spin' : ''}`} />
                  </button>
                )}
              </div>
            </form>

            {/* Home (Right) */}
            <button
              type="button"
              onClick={() => {
                onGoHome();
                setSheet('none');
              }}
              aria-label="Home"
              className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-slate-600 transition-colors hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800"
            >
              <Home className="h-4.5 w-4.5" />
            </button>
          </div>
        </div>
      </div>

      <p className="mt-3 text-center text-[11.5px] text-slate-500 dark:text-slate-400">
        बॉटम बार में कहीं भी 0.25 सेकंड होल्ड करें → टैब्स खुलेंगे · कार्ड को ऊपर स्वाइप करके टैब बंद करें
      </p>
    </div>
  );
}
