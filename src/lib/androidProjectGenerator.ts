import JSZip from 'jszip';
import type { AccountGroup, BrowserConfig, GeneratedFile, QuickSite } from '../types/browser';
import { DEFAULT_ACCOUNT_GROUPS, sanitizePackageId, SEARCH_ENGINES } from './browserUtils';

import workflowRaw from '../../.github/workflows/build-apk.yml?raw';
import mainActivityRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/MainActivity.kt?raw';
import tabManagerRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/TabManager.kt?raw';
import faviconLoaderRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/FaviconLoader.kt?raw';
import browserStoreRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/BrowserStore.kt?raw';
import patternLockViewRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/PatternLockView.kt?raw';
import appLockPermissionsRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/AppLockPermissions.kt?raw';
import appLockServiceRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/AppLockService.kt?raw';
import appLockManagerDialogRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/AppLockManagerDialog.kt?raw';
import adBlockEngineRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/AdBlockEngine.kt?raw';
import backgroundWebViewRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/BackgroundWebView.kt?raw';
import backgroundPlayServiceRaw from '../../android-project/app/src/main/java/com/turbobrowser/app/BackgroundPlayService.kt?raw';
import layoutXmlRaw from '../../android-project/app/src/main/res/layout/activity_main.xml?raw';
import manifestXmlRaw from '../../android-project/app/src/main/AndroidManifest.xml?raw';
import appGradleRaw from '../../android-project/app/build.gradle.kts?raw';
import stringsXmlRaw from '../../android-project/app/src/main/res/values/strings.xml?raw';
import colorsXmlRaw from '../../android-project/app/src/main/res/values/colors.xml?raw';
import themesXmlRaw from '../../android-project/app/src/main/res/values/themes.xml?raw';
import iconXmlRaw from '../../android-project/app/src/main/res/drawable/ic_launcher_turbo.xml?raw';
import icNavHomeRaw from '../../android-project/app/src/main/res/drawable/ic_nav_home.xml?raw';
import icNavSearchRaw from '../../android-project/app/src/main/res/drawable/ic_nav_search.xml?raw';
import icNavRefreshRaw from '../../android-project/app/src/main/res/drawable/ic_nav_refresh.xml?raw';
import icNavMenuRaw from '../../android-project/app/src/main/res/drawable/ic_nav_menu.xml?raw';
import icNavCloseRaw from '../../android-project/app/src/main/res/drawable/ic_nav_close.xml?raw';
import icNavPlusRaw from '../../android-project/app/src/main/res/drawable/ic_nav_plus.xml?raw';
import icNavSettingsRaw from '../../android-project/app/src/main/res/drawable/ic_nav_settings.xml?raw';
import settingsGradleRaw from '../../android-project/settings.gradle.kts?raw';
import rootGradleRaw from '../../android-project/build.gradle.kts?raw';
import gradlePropertiesRaw from '../../android-project/gradle.properties?raw';
import proguardRaw from '../../android-project/app/proguard-rules.pro?raw';

function escapeXml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function escapeKotlinString(value: string): string {
  return value.replace(/\\/g, '\\\\').replace(/"/g, '\\"');
}

function applyPackage(source: string, pkg: string): string {
  return source.replaceAll('com.turbobrowser.app', pkg);
}

export function generateAndroidProjectFiles(
  config: BrowserConfig,
  sites: QuickSite[],
  groups: AccountGroup[] = DEFAULT_ACCOUNT_GROUPS
): GeneratedFile[] {
  const appName = config.appName.trim() || 'TurboBrowser';
  const safeSlug = appName.replace(/[^a-zA-Z0-9_-]/g, '') || 'TurboBrowser';
  const pkg = sanitizePackageId(config.packageId);
  const pkgPath = pkg.replace(/\./g, '/');
  const accent = /^#[0-9A-Fa-f]{6}$/.test(config.accentColor) ? config.accentColor : '#3B82F6';
  const searchEngineBase = SEARCH_ENGINES[config.searchEngine].baseUrl;

  const groupsKotlinBlock = groups
    .map(
      (g) =>
        `                AccountGroup("${escapeKotlinString(g.id)}", "${escapeKotlinString(g.name)}", "${escapeKotlinString(g.color)}", "${escapeKotlinString(g.profileId)}", ${Boolean(g.isOther)})`
    )
    .join(',\n');

  const sitesKotlinBlock = sites
    .map((s, i) => {
      const grpId = s.groupId || groups.find((g) => g.isOther)?.id || 'grp-other';
      const profId = s.profileId || 'default';
      const profLabel = s.profileLabel || '';
      return `                QuickSite("${i + 1}", "${escapeKotlinString(s.name)}", "${escapeKotlinString(s.url)}", "${escapeKotlinString(profId)}", "${escapeKotlinString(profLabel)}", "${escapeKotlinString(grpId)}")`;
    })
    .join(',\n');

  const workflowYaml = workflowRaw
    .replaceAll('Build TurboBrowser APK', `Build ${appName} APK`)
    .replaceAll('Upload TurboBrowser APK', `Upload ${appName} APK`)
    .replaceAll('TurboBrowser-debug-apk', `${safeSlug}-debug-apk`);

  const browserStoreKt = applyPackage(browserStoreRaw, pkg)
    .replace(
      'https://www.google.com/search?q=',
      escapeKotlinString(searchEngineBase)
    )
    .replace(
      'https://www.google.com/search?q=',
      escapeKotlinString(searchEngineBase)
    )
    .replace(
      'prefs.getBoolean("ad_block", true)',
      `prefs.getBoolean("ad_block", ${config.adBlockEnabled})`
    )
    .replace(
      'prefs.getBoolean("popup_block", true)',
      `prefs.getBoolean("popup_block", ${config.popupBlockEnabled})`
    )
    .replace(
      'prefs.getBoolean("background_play", true)',
      `prefs.getBoolean("background_play", ${config.backgroundPlayEnabled})`
    )
    .replace(
      'prefs.getBoolean("desktop_mode", false)',
      `prefs.getBoolean("desktop_mode", ${config.desktopModeDefault})`
    )
    .replace(
      /val defaultGroups = mutableListOf\([\s\S]*?\n            \)/,
      `val defaultGroups = mutableListOf(\n${groupsKotlinBlock || '                AccountGroup("grp-other", "Other", "#F59E0B", "default", true)'}\n            )`
    )
    .replace(
      /val defaults = mutableListOf\([\s\S]*?\n            \)/,
      `val defaults = mutableListOf(\n${sitesKotlinBlock || '                QuickSite("1", "Google", "https://www.google.com", "default", "", "grp-other")'}\n            )`
    );

  const readmeMd = `# ${appName} — Android APK Project

Package ID: \`${pkg}\`

## Build APK automatically with GitHub Actions
1. Push all files from this ZIP into a GitHub repository.
2. Open the **Actions** tab on GitHub.
3. Wait for **Build ${appName} APK** to finish with a green check mark.
4. Download **${safeSlug}-debug-apk** from **Artifacts**.
5. Unzip and install \`app-debug.apk\` on your Android phone.

## Included Native Features
- Real \`android.webkit.WebView\` engine per tab (zero iframes)
- \`WebChromeClient.onCreateWindow()\` keeps user-clicked new tabs inside ${appName} (never Chrome)
- **Ad & Tracker Shield (\`AdBlockEngine.kt\`)**: 70+ ad/tracker hosts, URL heuristics, blocked request counter, and cosmetic CSS filter
- **Pop-up Blocker**: Automatically blocks non-user-gesture popup tabs
- **Background Audio Play (\`BackgroundPlayService.kt\` + \`BackgroundWebView.kt\`)**: Foreground media service with WakeLock and ongoing Stop notification
- Multi-tab switcher, private/incognito tabs, bookmarks, history, desktop site toggle
- ${sites.length} pre-configured Speed Dial quick sites
`;

  return [
    {
      path: '.github/workflows/build-apk.yml',
      language: 'yaml',
      label: 'build-apk.yml',
      summary: 'GitHub Actions cloud workflow that compiles the real APK automatically on push.',
      content: workflowYaml,
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/MainActivity.kt`,
      language: 'kotlin',
      label: 'MainActivity.kt',
      summary: 'Core browser engine with AdBlockEngine, pop-up blocker, BackgroundWebView, and internal new-tab control.',
      content: applyPackage(mainActivityRaw, pkg),
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/AdBlockEngine.kt`,
      language: 'kotlin',
      label: 'AdBlockEngine.kt',
      summary: '70+ ad/tracker host filter, URL heuristic blocking, cosmetic CSS hiding, and background visibility shim.',
      content: applyPackage(adBlockEngineRaw, pkg),
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/BackgroundPlayService.kt`,
      language: 'kotlin',
      label: 'BackgroundPlayService.kt',
      summary: 'Foreground mediaPlayback service with WakeLock and Stop notification for background audio.',
      content: applyPackage(backgroundPlayServiceRaw, pkg),
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/BackgroundWebView.kt`,
      language: 'kotlin',
      label: 'BackgroundWebView.kt',
      summary: 'Custom WebView keeping media playback active when screen locks or app minimizes.',
      content: applyPackage(backgroundWebViewRaw, pkg),
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/TabManager.kt`,
      language: 'kotlin',
      label: 'TabManager.kt',
      summary: 'Native multi-tab manager keeping live WebViews, snapshots, and non-destructive Home state.',
      content: applyPackage(tabManagerRaw, pkg),
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/FaviconLoader.kt`,
      language: 'kotlin',
      label: 'FaviconLoader.kt',
      summary: 'Async real website favicon loader with LruCache and distinct brand color fallbacks.',
      content: applyPackage(faviconLoaderRaw, pkg),
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/BrowserStore.kt`,
      language: 'kotlin',
      label: 'BrowserStore.kt',
      summary: `Persistent local store pre-seeded with ${sites.length} Quick Sites, Shield, Pop-up, Pattern Lock, and Background Play settings.`,
      content: browserStoreKt,
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/PatternLockView.kt`,
      language: 'kotlin',
      label: 'PatternLockView.kt',
      summary: 'Native 3x3 (9-dot) Pattern Lock canvas with midpoint auto-connect, haptics, and error shake.',
      content: applyPackage(patternLockViewRaw, pkg),
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/AppLockPermissions.kt`,
      language: 'kotlin',
      label: 'AppLockPermissions.kt',
      summary: 'Checks and directly opens real Android Usage Access, Overlay, and Battery Settings pages.',
      content: applyPackage(appLockPermissionsRaw, pkg),
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/AppLockService.kt`,
      language: 'kotlin',
      label: 'AppLockService.kt',
      summary: 'Foreground App Lock watcher displaying 3x3 pattern overlay over locked external apps.',
      content: applyPackage(appLockServiceRaw, pkg),
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/AppLockManagerDialog.kt`,
      language: 'kotlin',
      label: 'AppLockManagerDialog.kt',
      summary: 'Full-screen installed apps picker with live permission checklist and Settings deep-links.',
      content: applyPackage(appLockManagerDialogRaw, pkg),
    },
    {
      path: 'android-project/app/src/main/res/layout/activity_main.xml',
      language: 'xml',
      label: 'activity_main.xml',
      summary: 'Smart URL bar, progress indicator, WebView frame, Speed Dial home, and bottom thumb bar.',
      content: layoutXmlRaw,
    },
    {
      path: 'android-project/app/src/main/AndroidManifest.xml',
      language: 'xml',
      label: 'AndroidManifest.xml',
      summary: 'Internet, WakeLock, foreground media service, and Android 13/14 notification permissions.',
      content: applyPackage(manifestXmlRaw, pkg),
    },
    {
      path: 'android-project/app/build.gradle.kts',
      language: 'gradle',
      label: 'app/build.gradle.kts',
      summary: `Android SDK 34 app build file configured for ${pkg}.`,
      content: applyPackage(appGradleRaw, pkg),
    },
    {
      path: 'android-project/app/src/main/res/values/strings.xml',
      language: 'xml',
      label: 'strings.xml',
      summary: `Sets the installed Android app name to "${appName}".`,
      content: stringsXmlRaw.replace('TurboBrowser', escapeXml(appName)),
    },
    {
      path: 'android-project/app/src/main/res/values/colors.xml',
      language: 'xml',
      label: 'colors.xml',
      summary: `Applies custom accent color (${accent}) and Obsidian Dark tokens.`,
      content: colorsXmlRaw.replace('#3B82F6', accent),
    },
    {
      path: 'android-project/app/src/main/res/values/themes.xml',
      language: 'xml',
      label: 'themes.xml',
      summary: 'Material 3 dark browser theme configuration.',
      content: themesXmlRaw,
    },
    {
      path: 'android-project/app/src/main/res/drawable/ic_launcher_turbo.xml',
      language: 'xml',
      label: 'ic_launcher_turbo.xml',
      summary: 'Adaptive vector launcher icon tinted with your brand accent.',
      content: iconXmlRaw.replace('#3B82F6', accent),
    },
    {
      path: 'android-project/app/src/main/res/drawable/ic_nav_home.xml',
      language: 'xml',
      label: 'ic_nav_home.xml',
      summary: 'Minimalist rounded Home vector icon.',
      content: icNavHomeRaw,
    },
    {
      path: 'android-project/app/src/main/res/drawable/ic_nav_search.xml',
      language: 'xml',
      label: 'ic_nav_search.xml',
      summary: 'Minimalist Search vector icon.',
      content: icNavSearchRaw,
    },
    {
      path: 'android-project/app/src/main/res/drawable/ic_nav_refresh.xml',
      language: 'xml',
      label: 'ic_nav_refresh.xml',
      summary: 'Modern circular Refresh vector icon.',
      content: icNavRefreshRaw,
    },
    {
      path: 'android-project/app/src/main/res/drawable/ic_nav_menu.xml',
      language: 'xml',
      label: 'ic_nav_menu.xml',
      summary: 'Sharp 3-dot Menu vector icon.',
      content: icNavMenuRaw,
    },
    {
      path: 'android-project/app/src/main/res/drawable/ic_nav_close.xml',
      language: 'xml',
      label: 'ic_nav_close.xml',
      summary: 'Thin modern Close vector icon.',
      content: icNavCloseRaw,
    },
    {
      path: 'android-project/app/src/main/res/drawable/ic_nav_plus.xml',
      language: 'xml',
      label: 'ic_nav_plus.xml',
      summary: 'Minimalist Plus vector icon for Speed Dial.',
      content: icNavPlusRaw,
    },
    {
      path: 'android-project/app/src/main/res/drawable/ic_nav_settings.xml',
      language: 'xml',
      label: 'ic_nav_settings.xml',
      summary: 'Minimalist Settings gear icon for the Home-only Spaces & Apps manager.',
      content: icNavSettingsRaw,
    },
    {
      path: 'android-project/settings.gradle.kts',
      language: 'gradle',
      label: 'settings.gradle.kts',
      summary: 'Gradle project name and repository configuration.',
      content: settingsGradleRaw.replace('TurboBrowser', escapeKotlinString(appName)),
    },
    {
      path: 'android-project/build.gradle.kts',
      language: 'gradle',
      label: 'build.gradle.kts',
      summary: 'Root Android Gradle Plugin & Kotlin plugin versions.',
      content: rootGradleRaw,
    },
    {
      path: 'android-project/gradle.properties',
      language: 'properties',
      label: 'gradle.properties',
      summary: 'AndroidX, Kotlin style, and JVM build memory flags.',
      content: gradlePropertiesRaw,
    },
    {
      path: 'android-project/app/proguard-rules.pro',
      language: 'properties',
      label: 'proguard-rules.pro',
      summary: 'Release optimization keep rules.',
      content: proguardRaw,
    },
    {
      path: 'README.md',
      language: 'markdown',
      label: 'README.md',
      summary: 'Quick-start instructions for building the APK on GitHub Actions.',
      content: readmeMd,
    },
  ];
}

export async function downloadAndroidProjectZip(
  config: BrowserConfig,
  sites: QuickSite[],
  groups: AccountGroup[] = DEFAULT_ACCOUNT_GROUPS
): Promise<string> {
  const files = generateAndroidProjectFiles(config, sites, groups);
  const zip = new JSZip();
  for (const file of files) {
    zip.file(file.path, file.content);
  }
  const blob = await zip.generateAsync({ type: 'blob' });
  const safeName = (config.appName.trim() || 'TurboBrowser').replace(/[^a-zA-Z0-9_-]/g, '');
  const filename = `${safeName || 'TurboBrowser'}-android-apk-project.zip`;

  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  return filename;
}
