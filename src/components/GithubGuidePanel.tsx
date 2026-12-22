import { useState } from 'react';
import { Check, Download } from 'lucide-react';

const HERO_IMG_SRC = '/src/assets/images/turbobrowser_hero_visual_1797941993836.jpg';

interface GithubGuidePanelProps {
  appName: string;
  packageId: string;
  accentColor: string;
  siteCount: number;
  onDownloadZip: () => void;
  isExporting: boolean;
}

const BUILD_STEPS = [
  {
    id: 'step-1',
    title: '01. APK प्रोजेक्ट ZIP डाउनलोड करें',
    detail:
      'ऊपर "Download APK ZIP" बटन दबाएँ। इसमें आपका कस्टम Kotlin Multi-WebView कोड, Quick Sites, रंग और GitHub Actions फ़ाइल तैयार मिलती है।',
  },
  {
    id: 'step-2',
    title: '02. GitHub पर नई Repository बनाकर फ़ाइलें डालें',
    detail:
      'GitHub पर जाएँ → New Repository बनाएँ → ZIP अनज़िप करके सभी फ़ाइलें (`.github/workflows/build-apk.yml` और `android-project/` सहित) अपलोड या push करें।',
  },
  {
    id: 'step-3',
    title: '03. GitHub Actions में APK अपने आप बनेगी',
    detail:
      'GitHub के Actions टैब पर क्लिक करें। "Build TurboBrowser APK" लगभग 3–5 मिनट में Gradle से असली `app-debug.apk` तैयार कर देगा। PC पर Android Studio की ज़रूरत नहीं।',
  },
  {
    id: 'step-4',
    title: '04. Artifacts से डाउनलोड करके मोबाइल में इंस्टॉल करें',
    detail:
      'हरे निशान (✓) वाले बिल्ड को खोलें → नीचे Artifacts से `debug-apk` डाउनलोड करें → अनज़िप करके Android फ़ोन में `app-debug.apk` इंस्टॉल करें।',
  },
];

const COMPARISON_ROWS = [
  { feature: 'वेबसाइट बिना iframe सीधे खुलती है', webOnly: 'नहीं (ब्लॉक होती है)', apk: 'हाँ (असली WebView)' },
  { feature: 'नए टैब ऐप के अंदर खुलें (Chrome नहीं)', webOnly: 'नहीं (बाहर Chrome में)', apk: 'हाँ (onCreateWindow)' },
  { feature: 'Google, YouTube, Instagram लॉगिन', webOnly: 'सीमित / संभव नहीं', apk: 'पूरी तरह काम करता है' },
  { feature: 'अपना नाम, लोगो और launcher icon', webOnly: 'केवल शॉर्टकट', apk: 'पूरा नेटिव Android ऐप' },
  { feature: 'मोबाइल पर चलाना', webOnly: 'URL खोलकर', apk: 'APK इंस्टॉल करके' },
];

export function GithubGuidePanel({
  appName,
  packageId,
  accentColor,
  siteCount,
  onDownloadZip,
  isExporting,
}: GithubGuidePanelProps) {
  const [checkedSteps, setCheckedSteps] = useState<string[]>([]);
  const [heroFailed, setHeroFailed] = useState(false);

  const toggleStep = (id: string) => {
    setCheckedSteps((prev) =>
      prev.includes(id) ? prev.filter((s) => s !== id) : [...prev, id]
    );
  };

  return (
    <div className="space-y-6">
      {/* Visual Hero Banner */}
      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-[#131A26]">
        <div className="relative h-48 w-full overflow-hidden bg-[#0B0F17] sm:h-56">
          {!heroFailed ? (
            <img
              src={HERO_IMG_SRC}
              alt={`${appName} native multi-tab Android architecture`}
              referrerPolicy="no-referrer"
              onError={() => setHeroFailed(true)}
              className="h-full w-full object-cover"
            />
          ) : (
            <div className="h-full w-full bg-gradient-to-br from-[#0B0F17] via-[#131A26] to-[#1E3A8A]/40" />
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[#0B0F17]/90 via-[#0B0F17]/35 to-transparent" />
          <div className="absolute bottom-0 left-0 right-0 p-5">
            <h2 className="font-display text-2xl font-bold tracking-tight text-white [text-wrap:balance]">
              AI Studio → GitHub → {appName || 'TurboBrowser'} APK
            </h2>
            <p className="mt-1 text-xs text-slate-300 tabular-nums">
              {packageId} · {siteCount} pre-loaded sites · Gradle 8.7 Cloud Build
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-4 p-5">
          <p className="max-w-xl text-sm text-slate-600 dark:text-slate-400">
            आपका पूरा Android Kotlin ब्राउज़र प्रोजेक्ट इसी रिपॉजिटरी के{' '}
            <code className="font-mono text-xs text-slate-900 dark:text-slate-200">android-project/</code>{' '}
            फ़ोल्डर में पहले से तैयार है।
          </p>
          <button
            type="button"
            onClick={onDownloadZip}
            disabled={isExporting}
            style={{ backgroundColor: accentColor }}
            className="inline-flex h-10 items-center gap-2 rounded-lg px-4 text-xs font-semibold text-white transition-transform hover:opacity-95 active:scale-[0.98] disabled:opacity-60"
          >
            <Download className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{isExporting ? 'Preparing...' : 'Download Ready ZIP'}</span>
          </button>
        </div>
      </div>

      {/* URL vs APK Comparison */}
      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-[#131A26]">
        <div className="border-b border-slate-200 px-5 py-3.5 dark:border-slate-800">
          <h3 className="font-display text-base font-bold text-slate-900 dark:text-white">
            URL (वेब ऐप) बनाम Android APK — सीधा फ़र्क़
          </h3>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[480px] text-left text-xs">
            <thead>
              <tr className="border-b border-slate-200 bg-slate-50 text-slate-500 dark:border-slate-800 dark:bg-[#0B0F17]/60 dark:text-slate-400">
                <th className="px-5 py-3 font-semibold">फ़ीचर</th>
                <th className="px-5 py-3 font-semibold">सिर्फ़ URL (Web)</th>
                <th className="px-5 py-3 font-semibold text-slate-900 dark:text-white">Android APK</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {COMPARISON_ROWS.map((row) => (
                <tr key={row.feature}>
                  <td className="px-5 py-3 font-medium text-slate-800 dark:text-slate-200">
                    {row.feature}
                  </td>
                  <td className="px-5 py-3 text-slate-500 dark:text-slate-400">
                    {row.webOnly}
                  </td>
                  <td className="px-5 py-3 font-semibold" style={{ color: accentColor }}>
                    {row.apk}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Interactive 4-Step Checklist */}
      <div className="space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="font-display text-base font-bold text-slate-900 dark:text-white">
            मोबाइल APK बनाने के 4 आसान चरण
          </h3>
          <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
            {checkedSteps.length}/{BUILD_STEPS.length} done
          </span>
        </div>

        <div className="divide-y divide-slate-200 overflow-hidden rounded-2xl border border-slate-200 bg-white dark:divide-slate-800 dark:border-slate-800 dark:bg-[#131A26]">
          {BUILD_STEPS.map((step) => {
            const done = checkedSteps.includes(step.id);
            return (
              <button
                key={step.id}
                type="button"
                onClick={() => toggleStep(step.id)}
                className="flex w-full items-start gap-3.5 px-5 py-4 text-left transition-colors hover:bg-slate-50 dark:hover:bg-[#1B2434]/50"
              >
                <span
                  className={`mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-md border transition-colors ${
                    done
                      ? 'border-transparent text-white'
                      : 'border-slate-300 dark:border-slate-600'
                  }`}
                  style={done ? { backgroundColor: accentColor } : undefined}
                >
                  {done && <Check className="h-3.5 w-3.5" strokeWidth={2.5} />}
                </span>
                <div className="min-w-0">
                  <div
                    className={`text-sm font-semibold ${
                      done
                        ? 'text-slate-400 line-through dark:text-slate-500'
                        : 'text-slate-900 dark:text-white'
                    }`}
                  >
                    {step.title}
                  </div>
                  <p className="mt-1 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
                    {step.detail}
                  </p>
                </div>
              </button>
            );
          })}
        </div>
      </div>
    </div>
  );
}
