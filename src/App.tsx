import { useEffect, useRef, useState } from 'react';
import { BookOpen, Code2, Globe, LayoutGrid } from 'lucide-react';
import type {
  AccountGroup,
  BookmarkItem,
  BrowserConfig,
  BrowserTab,
  HistoryItem,
  QuickSite,
  SiteCategory,
  StudioView,
} from './types/browser';
import {
  DEFAULT_ACCOUNT_GROUPS,
  DEFAULT_CONFIG,
  DEFAULT_QUICK_SITES,
  deriveTitleFromUrl,
  GROUP_COLOR_SWATCHES,
  makeId,
  normalizeUrlInput,
  resolveInputToUrl,
} from './lib/browserUtils';
import { downloadAndroidProjectZip } from './lib/androidProjectGenerator';
import { Header } from './components/Header';
import { MobileBrowserFrame } from './components/MobileBrowserFrame';
import { QuickSitesManager } from './components/QuickSitesManager';
import { ApkStudioPanel } from './components/ApkStudioPanel';
import { GithubGuidePanel } from './components/GithubGuidePanel';

const STORAGE_KEYS = {
  config: 'turbobrowser.config.v1',
  groups: 'turbobrowser.groups.v3',
  sites: 'turbobrowser.sites.v3',
  bookmarks: 'turbobrowser.bookmarks.v1',
  history: 'turbobrowser.history.v1',
  theme: 'turbobrowser.theme.v1',
  accountSeq: 'turbobrowser.accountSeq.v1',
  appLock: 'turbobrowser.appLock.v1',
  extAppLock: 'turbobrowser.extAppLock.v1',
};

interface StoredExternalAppLock {
  enabled: boolean;
  lockedIds: string[];
}

interface StoredAppLock {
  enabled: boolean;
  salt: string;
  hash: string;
}

async function computePatternHash(salt: string, pattern: number[]): Promise<string> {
  const payload = `${salt}:${pattern.join('-')}`;
  const data = new TextEncoder().encode(payload);
  const digest = await crypto.subtle.digest('SHA-256', data);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

function makeSaltHex(): string {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  return Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

function readStorage<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function createEmptyTab(isIncognito = false, desktopDefault = false): BrowserTab {
  return {
    id: makeId('tab'),
    title: isIncognito ? 'Private Tab' : 'New Tab',
    url: '',
    historyStack: [],
    historyIndex: -1,
    isIncognito,
    isDesktopMode: desktopDefault,
    isLoading: false,
    progress: 0,
  };
}

export default function App() {
  const [config, setConfig] = useState<BrowserConfig>(() => ({
    ...DEFAULT_CONFIG,
    ...readStorage<Partial<BrowserConfig>>(STORAGE_KEYS.config, {}),
  }));
  const [accountGroups, setAccountGroups] = useState<AccountGroup[]>(() => {
    try {
      const raw = localStorage.getItem(STORAGE_KEYS.groups);
      if (raw === null) return DEFAULT_ACCOUNT_GROUPS;
      return JSON.parse(raw) as AccountGroup[];
    } catch {
      return DEFAULT_ACCOUNT_GROUPS;
    }
  });
  const [quickSites, setQuickSites] = useState<QuickSite[]>(() => {
    try {
      const raw = localStorage.getItem(STORAGE_KEYS.sites);
      if (raw === null) return DEFAULT_QUICK_SITES;
      return JSON.parse(raw) as QuickSite[];
    } catch {
      return DEFAULT_QUICK_SITES;
    }
  });
  const [bookmarks, setBookmarks] = useState<BookmarkItem[]>(() =>
    readStorage<BookmarkItem[]>(STORAGE_KEYS.bookmarks, [])
  );
  const [history, setHistory] = useState<HistoryItem[]>(() =>
    readStorage<HistoryItem[]>(STORAGE_KEYS.history, [])
  );
  const [isDark, setIsDark] = useState<boolean>(() =>
    readStorage<boolean>(STORAGE_KEYS.theme, true)
  );

  const [tabs, setTabs] = useState<BrowserTab[]>(() => [
    createEmptyTab(false, DEFAULT_CONFIG.desktopModeDefault),
  ]);
  const [activeTabId, setActiveTabId] = useState<string>(() => tabs[0].id);
  const [activeView, setActiveView] = useState<StudioView>('browser');
  const [isExporting, setIsExporting] = useState(false);
  const [toast, setToast] = useState<string | null>(null);
  const [appLock, setAppLock] = useState<StoredAppLock>(() =>
    readStorage<StoredAppLock>(STORAGE_KEYS.appLock, { enabled: false, salt: '', hash: '' })
  );
  const [extAppLock, setExtAppLock] = useState<StoredExternalAppLock>(() =>
    readStorage<StoredExternalAppLock>(STORAGE_KEYS.extAppLock, { enabled: false, lockedIds: [] })
  );
  const accountSeqRef = useRef<number>(readStorage<number>(STORAGE_KEYS.accountSeq, 2));

  const loadTimerRef = useRef<number | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const activeTab = tabs.find((t) => t.id === activeTabId) ?? tabs[0];

  useEffect(() => {
    document.documentElement.classList.toggle('dark', isDark);
    localStorage.setItem(STORAGE_KEYS.theme, JSON.stringify(isDark));
  }, [isDark]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.config, JSON.stringify(config));
  }, [config]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.groups, JSON.stringify(accountGroups));
  }, [accountGroups]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.sites, JSON.stringify(quickSites));
  }, [quickSites]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.bookmarks, JSON.stringify(bookmarks));
  }, [bookmarks]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.history, JSON.stringify(history));
  }, [history]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.appLock, JSON.stringify(appLock));
  }, [appLock]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.extAppLock, JSON.stringify(extAppLock));
  }, [extAppLock]);

  const handleToggleExtAppLock = () => {
    if (!extAppLock.enabled && !(appLock.enabled && appLock.hash)) {
      showToast('Set a 3×3 pattern lock first');
      return false;
    }
    const next = !extAppLock.enabled;
    setExtAppLock((prev) => ({ ...prev, enabled: next }));
    showToast(next ? 'External App Lock ON (APK permissions required on phone)' : 'External App Lock paused');
    return true;
  };

  const handleToggleLockedAppId = (appId: string) => {
    setExtAppLock((prev) => {
      const exists = prev.lockedIds.includes(appId);
      const nextIds = exists
        ? prev.lockedIds.filter((id) => id !== appId)
        : [...prev.lockedIds, appId];
      return { ...prev, lockedIds: nextIds };
    });
  };

  const handleSaveAppLockPattern = async (pattern: number[]) => {
    const salt = makeSaltHex();
    const hash = await computePatternHash(salt, pattern);
    setAppLock({ enabled: true, salt, hash });
    showToast('Pattern lock enabled');
  };

  const handleVerifyAppLockPattern = async (pattern: number[]) => {
    if (!appLock.salt || !appLock.hash) return false;
    const computed = await computePatternHash(appLock.salt, pattern);
    return computed === appLock.hash;
  };

  const handleClearAppLockPattern = () => {
    setAppLock({ enabled: false, salt: '', hash: '' });
    showToast('Pattern lock turned OFF');
  };

  useEffect(() => {
    return () => {
      if (loadTimerRef.current) window.clearTimeout(loadTimerRef.current);
      if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    };
  }, []);

  const showToast = (message: string) => {
    setToast(message);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToast(null), 2600);
  };

  const triggerLoadingAnimation = (tabId: string) => {
    if (loadTimerRef.current) window.clearTimeout(loadTimerRef.current);
    setTabs((prev) =>
      prev.map((t) => (t.id === tabId ? { ...t, isLoading: true, progress: 38 } : t))
    );
    loadTimerRef.current = window.setTimeout(() => {
      setTabs((prev) =>
        prev.map((t) => (t.id === tabId ? { ...t, progress: 82 } : t))
      );
      loadTimerRef.current = window.setTimeout(() => {
        setTabs((prev) =>
          prev.map((t) => (t.id === tabId ? { ...t, isLoading: false, progress: 100 } : t))
        );
      }, 140);
    }, 120);
  };

  const recordHistory = (title: string, url: string, isIncognito: boolean) => {
    if (isIncognito || !url) return;
    setHistory((prev) => {
      const cleaned = prev.filter((item) => item.url !== url);
      return [{ id: makeId('hist'), title, url, visitedAt: Date.now() }, ...cleaned].slice(0, 120);
    });
  };

  const handleNavigate = (rawInput: string) => {
    const resolved = resolveInputToUrl(rawInput, config.searchEngine);
    if (!resolved) return;
    const title = deriveTitleFromUrl(resolved);

    setTabs((prev) =>
      prev.map((tab) => {
        if (tab.id !== activeTab.id) return tab;
        const baseStack = tab.historyStack.slice(0, tab.historyIndex + 1);
        const nextStack = [...baseStack, resolved];
        return {
          ...tab,
          url: resolved,
          title,
          historyStack: nextStack,
          historyIndex: nextStack.length - 1,
          openedFromTabTitle: undefined,
        };
      })
    );
    recordHistory(title, resolved, activeTab.isIncognito);
    triggerLoadingAnimation(activeTab.id);
    setActiveView('browser');
  };

  const handleBack = () => {
    if (activeTab.historyIndex > 0) {
      const nextIndex = activeTab.historyIndex - 1;
      const targetUrl = activeTab.historyStack[nextIndex];
      setTabs((prev) =>
        prev.map((t) =>
          t.id === activeTab.id
            ? {
                ...t,
                url: targetUrl,
                title: deriveTitleFromUrl(targetUrl),
                historyIndex: nextIndex,
                openedFromTabTitle: undefined,
              }
            : t
        )
      );
      triggerLoadingAnimation(activeTab.id);
    } else if (activeTab.url) {
      handleGoHome();
    }
  };

  const handleForward = () => {
    if (activeTab.historyIndex < activeTab.historyStack.length - 1) {
      const nextIndex = activeTab.historyIndex + 1;
      const targetUrl = activeTab.historyStack[nextIndex];
      setTabs((prev) =>
        prev.map((t) =>
          t.id === activeTab.id
            ? {
                ...t,
                url: targetUrl,
                title: deriveTitleFromUrl(targetUrl),
                historyIndex: nextIndex,
                openedFromTabTitle: undefined,
              }
            : t
        )
      );
      triggerLoadingAnimation(activeTab.id);
    }
  };

  const handleReload = () => {
    if (!activeTab.url) return;
    triggerLoadingAnimation(activeTab.id);
  };

  const handleGoHome = () => {
    setTabs((prev) =>
      prev.map((t) =>
        t.id === activeTab.id
          ? {
              ...t,
              url: '',
              title: t.isIncognito ? 'Private Tab' : 'New Tab',
              historyIndex: -1,
              openedFromTabTitle: undefined,
            }
          : t
      )
    );
  };

  const nextAccountLabel = () => {
    const num = accountSeqRef.current;
    accountSeqRef.current = num + 1;
    localStorage.setItem(STORAGE_KEYS.accountSeq, JSON.stringify(accountSeqRef.current));
    return `A${num}`;
  };

  const handleCreateTab = (
    initialUrl = '',
    isIncognito = false,
    openedFromTitle?: string,
    profileId = 'default',
    profileLabel = ''
  ) => {
    const resolved = initialUrl ? resolveInputToUrl(initialUrl, config.searchEngine) : '';
    const title = resolved
      ? deriveTitleFromUrl(resolved)
      : isIncognito
        ? 'Private Tab'
        : profileId !== 'default' && profileLabel
          ? `${profileLabel} Tab`
          : 'New Tab';
    const newTab: BrowserTab = {
      id: makeId('tab'),
      title,
      url: resolved,
      historyStack: resolved ? [resolved] : [],
      historyIndex: resolved ? 0 : -1,
      isIncognito,
      isDesktopMode: config.desktopModeDefault,
      isLoading: false,
      progress: 0,
      openedFromTabTitle: openedFromTitle,
      profileId,
      profileLabel,
    };
    setTabs((prev) => [...prev, newTab]);
    setActiveTabId(newTab.id);
    if (resolved) {
      recordHistory(title, resolved, isIncognito);
      triggerLoadingAnimation(newTab.id);
      if (openedFromTitle) {
        showToast(`Opened "${title}" inside a new ${config.appName} tab`);
      }
    } else if (profileId !== 'default' && profileLabel) {
      showToast(`Separate account tab (${profileLabel}) ready`);
    }
  };

  const handleOpenQuickSite = (site: QuickSite) => {
    const siteProfile = site.profileId || 'default';
    const activeProfile = activeTab.profileId || 'default';
    if (!activeTab.isIncognito && activeProfile === siteProfile) {
      handleNavigate(site.url);
    } else {
      handleCreateTab(site.url, false, undefined, siteProfile, site.profileLabel || '');
    }
  };

  const handleCloseTab = (id: string) => {
    setTabs((prev) => {
      if (prev.length === 1) {
        const fresh = createEmptyTab(false, config.desktopModeDefault);
        setActiveTabId(fresh.id);
        return [fresh];
      }
      const idx = prev.findIndex((t) => t.id === id);
      const remaining = prev.filter((t) => t.id !== id);
      if (id === activeTabId) {
        const nextTab = remaining[Math.max(0, idx - 1)] ?? remaining[0];
        setActiveTabId(nextTab.id);
      }
      return remaining;
    });
  };

  const handleCloseAllTabs = () => {
    const fresh = createEmptyTab(false, config.desktopModeDefault);
    setTabs([fresh]);
    setActiveTabId(fresh.id);
    showToast('All tabs closed');
  };

  const handleToggleBookmark = (title: string, url: string) => {
    setBookmarks((prev) => {
      const exists = prev.some((b) => b.url === url);
      if (exists) {
        showToast('Bookmark removed');
        return prev.filter((b) => b.url !== url);
      }
      showToast('Bookmark saved');
      return [{ id: makeId('bm'), title, url, addedAt: Date.now() }, ...prev];
    });
  };

  const handleRemoveBookmark = (id: string) => {
    setBookmarks((prev) => prev.filter((b) => b.id !== id));
    showToast('Bookmark removed');
  };

  const handleAddGroup = (name: string, color: string, emailHint = '') => {
    const cleanName = name.trim();
    if (!cleanName) return;
    const id = makeId('grp');
    const profileId = `acct_${Date.now()}`;
    const newGroup: AccountGroup = {
      id,
      name: cleanName,
      emailHint: emailHint.trim() || 'Isolated account',
      color: color || GROUP_COLOR_SWATCHES[0].value,
      profileId,
      createdAt: Date.now(),
    };
    setAccountGroups((prev) => {
      const otherIdx = prev.findIndex((g) => g.isOther || g.id === 'grp-other');
      if (otherIdx === -1) return [...prev, newGroup];
      return [...prev.slice(0, otherIdx), newGroup, ...prev.slice(otherIdx)];
    });
    showToast(`Added "${cleanName}" space`);
  };

  const handleUpdateGroup = (id: string, patch: Partial<Pick<AccountGroup, 'name' | 'color' | 'emailHint'>>) => {
    setAccountGroups((prev) =>
      prev.map((g) => (g.id === id ? { ...g, ...patch } : g))
    );
    if (patch.name) {
      setQuickSites((prev) =>
        prev.map((s) => (s.groupId === id ? { ...s, profileLabel: patch.name } : s))
      );
    }
    showToast('Space updated');
  };

  const handleDeleteGroup = (id: string) => {
    const target = accountGroups.find((g) => g.id === id);
    if (!target) return;
    setAccountGroups((prev) => prev.filter((g) => g.id !== id));
    setQuickSites((prev) => prev.filter((s) => s.groupId !== id));
    showToast(`Deleted "${target.name}"`);
  };

  const handleClearAllDefaults = () => {
    setAccountGroups([]);
    setQuickSites([]);
    showToast('All tabs and apps cleared — clean home ready');
  };

  const handleRestoreDefaults = () => {
    setAccountGroups(DEFAULT_ACCOUNT_GROUPS);
    setQuickSites(DEFAULT_QUICK_SITES);
    showToast('Default 4 account spaces restored');
  };

  const handleMoveSiteInGroup = (groupId: string, siteId: string, direction: 'left' | 'right') => {
    setQuickSites((prev) => {
      const indices: number[] = [];
      prev.forEach((s, idx) => {
        if ((s.groupId || 'grp-other') === groupId) indices.push(idx);
      });
      const posInGroup = indices.findIndex((i) => prev[i].id === siteId);
      if (posInGroup === -1) return prev;
      const targetPos = direction === 'left' ? posInGroup - 1 : posInGroup + 1;
      if (targetPos < 0 || targetPos >= indices.length) return prev;
      const next = [...prev];
      const idxA = indices[posInGroup];
      const idxB = indices[targetPos];
      const temp = next[idxA];
      next[idxA] = next[idxB];
      next[idxB] = temp;
      return next;
    });
  };

  const handleAddSite = (
    name: string,
    rawUrl: string,
    category: Exclude<SiteCategory, 'All'> = 'Tools',
    accent = config.accentColor,
    separateAccount = false,
    customAccountLabel = '',
    groupId?: string
  ) => {
    const normalized = normalizeUrlInput(rawUrl);
    if (!normalized) return;
    const otherGroup = accountGroups.find((g) => g.isOther || g.id === 'grp-other') ?? accountGroups[accountGroups.length - 1];
    const targetGroup = groupId
      ? accountGroups.find((g) => g.id === groupId) ?? otherGroup
      : otherGroup;
    const profileId = separateAccount
      ? `acct_${Date.now()}`
      : targetGroup?.profileId || 'default';
    const profileLabel = separateAccount
      ? customAccountLabel.trim() || nextAccountLabel()
      : targetGroup && !targetGroup.isOther
        ? targetGroup.name
        : '';
    setQuickSites((prev) => [
      ...prev,
      {
        id: makeId('site'),
        name,
        url: normalized,
        category,
        accent,
        createdAt: Date.now(),
        groupId: targetGroup?.id || 'grp-other',
        profileId,
        profileLabel,
      },
    ]);
    showToast(
      targetGroup
        ? `Added "${name}" to ${targetGroup.name}`
        : `Added "${name}" to Speed Dial`
    );
  };

  const handleUpdateSite = (
    id: string,
    patch: { name?: string; url?: string; groupId?: string }
  ) => {
    setQuickSites((prev) =>
      prev.map((s) => {
        if (s.id !== id) return s;
        const nextGroup = patch.groupId
          ? accountGroups.find((g) => g.id === patch.groupId)
          : accountGroups.find((g) => g.id === s.groupId);
        const normalizedUrl = patch.url ? normalizeUrlInput(patch.url) : s.url;
        return {
          ...s,
          name: patch.name !== undefined ? patch.name.trim() || s.name : s.name,
          url: normalizedUrl || s.url,
          groupId: nextGroup?.id ?? s.groupId,
          profileId: nextGroup ? nextGroup.profileId : s.profileId,
          profileLabel: nextGroup && !nextGroup.isOther ? nextGroup.name : '',
        };
      })
    );
    showToast('App updated');
  };

  const handleRemoveSite = (id: string) => {
    setQuickSites((prev) => prev.filter((s) => s.id !== id));
    showToast('Shortcut removed');
  };

  const handleUpdateConfig = (patch: Partial<BrowserConfig>) => {
    setConfig((prev) => ({ ...prev, ...patch }));
  };

  const handleCopyText = async (text: string, label: string) => {
    try {
      await navigator.clipboard.writeText(text);
      showToast(`${label} copied to clipboard`);
    } catch {
      showToast('Could not copy automatically — select text manually');
    }
  };

  const handleDownloadZip = async () => {
    setIsExporting(true);
    try {
      const filename = await downloadAndroidProjectZip(config, quickSites, accountGroups);
      showToast(`Downloaded ${filename}`);
    } catch {
      showToast('ZIP export failed — please try again');
    } finally {
      setIsExporting(false);
    }
  };

  const desktopSidePanel =
    activeView === 'sites' ? (
      <QuickSitesManager
        sites={quickSites}
        groups={accountGroups}
        accentColor={config.accentColor}
        onAddSite={(name, url, category, accent, groupId) =>
          handleAddSite(name, url, category, accent, false, '', groupId)
        }
        onRemoveSite={handleRemoveSite}
        onOpenSite={(url) => handleNavigate(url)}
        onResetDefaults={() => {
          setAccountGroups(DEFAULT_ACCOUNT_GROUPS);
          setQuickSites(DEFAULT_QUICK_SITES);
          showToast('Default spaces and websites restored');
        }}
      />
    ) : activeView === 'studio' ? (
      <ApkStudioPanel
        config={config}
        sites={quickSites}
        isDark={isDark}
        onToggleTheme={() => setIsDark((d) => !d)}
        onUpdateConfig={handleUpdateConfig}
        onCopyText={handleCopyText}
        onDownloadZip={handleDownloadZip}
        isExporting={isExporting}
      />
    ) : activeView === 'guide' ? (
      <GithubGuidePanel
        appName={config.appName}
        packageId={config.packageId}
        accentColor={config.accentColor}
        siteCount={quickSites.length}
        onDownloadZip={handleDownloadZip}
        isExporting={isExporting}
      />
    ) : (
      /* Default "Browser" view: Overview + Quick Actions right beside the live phone */
      <div className="space-y-8">
        <div>
          <h1 className="font-display text-[clamp(2rem,3.4vw,3rem)] font-bold leading-[1.12] tracking-tight text-slate-900 dark:text-white [text-wrap:balance]">
            आपका अपना मोबाइल ब्राउज़र, असली Android APK में
          </h1>
          <p className="mt-3 max-w-2xl text-[15px] leading-relaxed text-slate-600 dark:text-slate-400">
            बाईं तरफ़ के लाइव प्रीव्यू में टैब खोलकर, बुकमार्क सेव करके और URL जोड़कर टेस्ट करें। असली मोबाइल APK में हर वेबसाइट बिना iframe सीधे Android{' '}
            <code className="font-mono text-xs text-slate-900 dark:text-slate-200">WebView</code>{' '}
            में खुलती है और नए टैब कभी Chrome में नहीं जाते।
          </p>
        </div>

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
          <div className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#131A26]">
            <div className="text-2xl font-bold text-slate-900 dark:text-white tabular-nums">
              {quickSites.length}
            </div>
            <div className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              Speed Dial sites bundled in APK
            </div>
          </div>
          <div className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#131A26]">
            <div className="text-2xl font-bold text-slate-900 dark:text-white tabular-nums">
              {tabs.length}
            </div>
            <div className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              Active tabs in live preview
            </div>
          </div>
          <div className="rounded-2xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-[#131A26]">
            <div className="text-2xl font-bold text-slate-900 dark:text-white tabular-nums">
              20
            </div>
            <div className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              Android Kotlin & CI files ready
            </div>
          </div>
        </div>

        <div className="divide-y divide-slate-200 overflow-hidden rounded-2xl border border-slate-200 bg-white dark:divide-slate-800 dark:border-slate-800 dark:bg-[#131A26]">
          <div className="px-5 py-4">
            <h2 className="font-display text-base font-bold text-slate-900 dark:text-white">
              What is included in your Android APK
            </h2>
          </div>
          {[
            {
              title: 'Zero iframe WebView Engine',
              desc: 'हर टैब के लिए असली android.webkit.WebView — YouTube, Instagram, Google और सभी लॉगिन वेबसाइटें सीधे खुलती हैं।',
            },
            {
              title: 'Internal New-Tab Control & Pop-up Blocker',
              desc: 'यूज़र द्वारा क्लिक किए लिंक TurboBrowser के अंदर नए टैब में खुलते हैं, और अपने आप खुलने वाले पॉप-अप विज्ञापन ब्लॉक रहते हैं।',
            },
            {
              title: 'Advanced Ad & Tracker Shield (70+ Networks)',
              desc: 'बड़ी ब्लॉकलिस्ट, URL फ़िल्टर, CSS कॉस्मेटिक विज्ञापन हाइडिंग और ब्लॉक किए गए रिक्वेस्ट की लाइव गिनती।',
            },
            {
              title: 'Background Audio Playback Service',
              desc: 'Foreground mediaPlayback सेवा + WakeLock + Stop नोटिफिकेशन — स्क्रीन बंद या ऐप बदलने पर भी ऑडियो चालू रखने के लिए।',
            },
          ].map((item) => (
            <div key={item.title} className="px-5 py-3.5">
              <div className="text-sm font-semibold text-slate-900 dark:text-white">
                {item.title}
              </div>
              <p className="mt-0.5 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
                {item.desc}
              </p>
            </div>
          ))}
        </div>

        <div className="flex flex-wrap gap-3">
          <button
            type="button"
            onClick={() => setActiveView('sites')}
            className="inline-flex h-11 items-center gap-2 rounded-xl border border-slate-200 bg-white px-4 text-sm font-medium text-slate-800 transition-colors hover:bg-slate-50 dark:border-slate-700 dark:bg-[#131A26] dark:text-slate-100 dark:hover:bg-[#1B2434]"
          >
            <LayoutGrid className="h-4 w-4 text-slate-500" />
            <span>Manage Quick Sites</span>
          </button>
          <button
            type="button"
            onClick={() => setActiveView('studio')}
            className="inline-flex h-11 items-center gap-2 rounded-xl border border-slate-200 bg-white px-4 text-sm font-medium text-slate-800 transition-colors hover:bg-slate-50 dark:border-slate-700 dark:bg-[#131A26] dark:text-slate-100 dark:hover:bg-[#1B2434]"
          >
            <Code2 className="h-4 w-4 text-slate-500" />
            <span>Inspect Kotlin Code</span>
          </button>
          <button
            type="button"
            onClick={() => setActiveView('guide')}
            style={{ backgroundColor: config.accentColor }}
            className="inline-flex h-11 items-center gap-2 rounded-xl px-5 text-sm font-semibold text-white transition-transform hover:opacity-95 active:scale-[0.98]"
          >
            <BookOpen className="h-4 w-4" />
            <span>How to build APK on GitHub</span>
          </button>
        </div>
      </div>
    );

  return (
    <div className="min-h-screen bg-[#F8FAFC] text-[#0F172A] dark:bg-[#0B0F17] dark:text-[#F1F5F9]">
      <Header
        appName={config.appName}
        activeView={activeView}
        onChangeView={setActiveView}
        onDownloadZip={handleDownloadZip}
        accentColor={config.accentColor}
        isExporting={isExporting}
      />

      {/* Responsive Desktop 2-Column Workspace / Mobile Single Column */}
      <main className="mx-auto max-w-[1440px] px-4 pb-24 pt-6 sm:px-6 md:pb-12 lg:px-8 lg:pt-8">
        <div className="grid grid-cols-1 items-start gap-8 lg:grid-cols-[410px_minmax(0,1fr)] xl:gap-12">
          {/* Interactive Mobile Browser Preview */}
          <div className={`${activeView !== 'browser' ? 'hidden lg:block' : 'block'} lg:sticky lg:top-24`}>
            <MobileBrowserFrame
              config={config}
              tabs={tabs}
              activeTab={activeTab}
              accountGroups={accountGroups}
              quickSites={quickSites}
              bookmarks={bookmarks}
              history={history}
              onNavigate={handleNavigate}
              onBack={handleBack}
              onForward={handleForward}
              onReload={handleReload}
              onGoHome={handleGoHome}
              onCreateTab={handleCreateTab}
              onSwitchTab={(id) => setActiveTabId(id)}
              onCloseTab={handleCloseTab}
              onCloseAllTabs={handleCloseAllTabs}
              onToggleBookmark={handleToggleBookmark}
              onRemoveBookmark={handleRemoveBookmark}
              onClearHistory={() => {
                setHistory([]);
                showToast('History cleared');
              }}
              onToggleDesktopTab={() =>
                setTabs((prev) =>
                  prev.map((t) =>
                    t.id === activeTab.id ? { ...t, isDesktopMode: !t.isDesktopMode } : t
                  )
                )
              }
              onToggleAdBlock={() => {
                setConfig((prev) => ({ ...prev, adBlockEnabled: !prev.adBlockEnabled }));
                showToast(`Ad Shield ${!config.adBlockEnabled ? 'enabled' : 'disabled'}`);
              }}
              onTogglePopupBlock={() => {
                setConfig((prev) => ({ ...prev, popupBlockEnabled: !prev.popupBlockEnabled }));
                showToast(`Pop-up Blocker ${!config.popupBlockEnabled ? 'enabled' : 'disabled'}`);
              }}
              onToggleBackgroundPlay={() => {
                setConfig((prev) => ({ ...prev, backgroundPlayEnabled: !prev.backgroundPlayEnabled }));
                showToast(`Background Audio Play ${!config.backgroundPlayEnabled ? 'enabled' : 'disabled'}`);
              }}
              onOpenQuickSite={handleOpenQuickSite}
              onCreateSeparateAccountTab={() => {
                const label = nextAccountLabel();
                handleCreateTab('', false, undefined, `acct_${Date.now()}`, label);
              }}
              onQuickAddSite={(name, url, separateAccount, accountLabel, groupId) =>
                handleAddSite(name, url, 'Tools', config.accentColor, separateAccount, accountLabel, groupId)
              }
              onUpdateSite={handleUpdateSite}
              onRemoveSite={handleRemoveSite}
              onAddGroup={handleAddGroup}
              onUpdateGroup={handleUpdateGroup}
              onDeleteGroup={handleDeleteGroup}
              onMoveSiteInGroup={handleMoveSiteInGroup}
              onClearAllDefaults={handleClearAllDefaults}
              onRestoreDefaults={handleRestoreDefaults}
              appLockEnabled={appLock.enabled && Boolean(appLock.hash)}
              onSaveAppLockPattern={handleSaveAppLockPattern}
              onVerifyAppLockPattern={handleVerifyAppLockPattern}
              onClearAppLockPattern={handleClearAppLockPattern}
              extAppLockEnabled={extAppLock.enabled}
              lockedAppIds={extAppLock.lockedIds}
              onToggleExtAppLock={handleToggleExtAppLock}
              onToggleLockedAppId={handleToggleLockedAppId}
            />
          </div>

          {/* Right Studio Panel */}
          <div className="min-w-0">
            {desktopSidePanel}
          </div>
        </div>
      </main>

      {/* Mobile Bottom Navigation Bar (only on small screens, compact height <=15% viewport cap) */}
      <nav
        aria-label="Mobile workspace navigation"
        className="fixed bottom-0 left-0 right-0 z-40 grid h-14 grid-cols-4 border-t border-slate-200 bg-white/95 backdrop-blur-md md:hidden pb-safe dark:border-slate-800 dark:bg-[#0B0F17]/95"
      >
        {[
          { id: 'browser' as StudioView, label: 'Browser', icon: Globe },
          { id: 'sites' as StudioView, label: 'Sites', icon: LayoutGrid },
          { id: 'studio' as StudioView, label: 'APK Code', icon: Code2 },
          { id: 'guide' as StudioView, label: 'Guide', icon: BookOpen },
        ].map((item) => {
          const Icon = item.icon;
          const active = activeView === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => setActiveView(item.id)}
              className={`flex flex-col items-center justify-center gap-0.5 text-[10px] font-medium transition-colors ${
                active ? 'text-slate-900 dark:text-white' : 'text-slate-500 dark:text-slate-400'
              }`}
              style={active ? { color: config.accentColor } : undefined}
            >
              <Icon className="h-5 w-5" />
              <span>{item.label}</span>
            </button>
          );
        })}
      </nav>

      {/* Lightweight Toast Notification */}
      {toast && (
        <div
          role="status"
          aria-live="polite"
          className="fixed bottom-20 left-1/2 z-50 -translate-x-1/2 rounded-xl border border-slate-700 bg-slate-900 px-4 py-2.5 text-xs font-medium text-white shadow-xl md:bottom-6 dark:border-slate-700 dark:bg-[#1B2434]"
        >
          {toast}
        </div>
      )}
    </div>
  );
}
