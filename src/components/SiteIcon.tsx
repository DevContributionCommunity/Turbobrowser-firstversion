interface SiteIconProps {
  name: string;
  url: string;
  fallbackColor: string;
  className?: string;
}

export function SiteIcon({ name, url, fallbackColor, className = 'h-13 w-13 rounded-[18px]' }: SiteIconProps) {
  const key = `${name} ${url}`.toLowerCase();

  if (key.includes('youtube')) {
    return (
      <div className={`flex items-center justify-center bg-[#FF0000] text-white shadow-sm ${className}`}>
        <svg viewBox="0 0 24 24" className="h-6 w-6 fill-current" aria-hidden="true">
          <path d="M23.5 6.2a3 3 0 0 0-2.1-2.1C19.5 3.6 12 3.6 12 3.6s-7.5 0-9.4.5A3 3 0 0 0 .5 6.2C0 8.1 0 12 0 12s0 3.9.5 5.8a3 3 0 0 0 2.1 2.1c1.9.5 9.4.5 9.4.5s7.5 0 9.4-.5a3 3 0 0 0 2.1-2.1c.5-1.9.5-5.8.5-5.8s0-3.9-.5-5.8zM9.6 15.6V8.4l6.3 3.6-6.3 3.6z" />
        </svg>
      </div>
    );
  }

  if (key.includes('gmail') || key.includes('mail.google')) {
    return (
      <div className={`flex items-center justify-center bg-white shadow-sm ring-1 ring-slate-200 dark:ring-slate-700 ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5.5 w-5.5" aria-hidden="true">
          <path fill="#EA4335" d="M3 6.5V18a1.5 1.5 0 0 0 1.5 1.5H6V10l6 4.5L18 10v9.5h1.5A1.5 1.5 0 0 0 21 18V6.5A1.5 1.5 0 0 0 18.6 5.3L12 10.25 5.4 5.3A1.5 1.5 0 0 0 3 6.5z" />
          <path fill="#4285F4" d="M3 6.5V18a1.5 1.5 0 0 0 1.5 1.5H6V10L3 7.75z" />
          <path fill="#34A853" d="M21 6.5V18a1.5 1.5 0 0 1-1.5 1.5H18V10l3-2.25z" />
          <path fill="#FBBC05" d="M12 10.25L18.6 5.3A1.5 1.5 0 0 1 21 6.5v1.25L12 14.5z" />
        </svg>
      </div>
    );
  }

  if (key.includes('drive.google') || key === 'drive ' || key.startsWith('drive ')) {
    return (
      <div className={`flex items-center justify-center bg-white shadow-sm ring-1 ring-slate-200 dark:ring-slate-700 ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5.5 w-5.5" aria-hidden="true">
          <path fill="#4285F4" d="M7.7 19.5h10.8l2.5-4.3H10.2z" />
          <path fill="#0F9D58" d="M8.5 4.5L3 14.2l2.5 4.3 5.5-9.7z" />
          <path fill="#FBBC05" d="M15.5 4.5h-7l5.5 9.7h7z" />
        </svg>
      </div>
    );
  }

  if (key.includes('docs.google') || key.startsWith('docs ')) {
    return (
      <div className={`flex items-center justify-center bg-[#4285F4] text-white shadow-sm ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5.5 w-5.5 fill-none stroke-current" strokeWidth="2" aria-hidden="true">
          <path d="M6 3h9l4 4v14H6z" />
          <path d="M9 12h6M9 16h4" />
        </svg>
      </div>
    );
  }

  if (key.includes('calendar')) {
    return (
      <div className={`flex items-center justify-center bg-white shadow-sm ring-1 ring-slate-200 dark:ring-slate-700 ${className}`}>
        <div className="flex h-6 w-6 flex-col items-center justify-center rounded-md border border-[#1A73E8] text-[#1A73E8]">
          <div className="h-1.5 w-full bg-[#1A73E8]" />
          <span className="font-display text-[10px] font-bold leading-tight tabular-nums">31</span>
        </div>
      </div>
    );
  }

  if (key.includes('maps.google') || key.startsWith('maps ')) {
    return (
      <div className={`flex items-center justify-center bg-white shadow-sm ring-1 ring-slate-200 dark:ring-slate-700 ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5.5 w-5.5" aria-hidden="true">
          <path fill="#EA4335" d="M12 2a7 7 0 0 0-7 7c0 5.25 7 13 7 13s7-7.75 7-13a7 7 0 0 0-7-7z" />
          <circle cx="12" cy="9" r="2.7" fill="#FFFFFF" />
        </svg>
      </div>
    );
  }

  if (key.includes('google')) {
    return (
      <div className={`flex items-center justify-center bg-white shadow-sm ring-1 ring-slate-200 dark:ring-slate-700 ${className}`}>
        <svg viewBox="0 0 24 24" className="h-6 w-6" aria-hidden="true">
          <path fill="#4285F4" d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z" />
          <path fill="#34A853" d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z" />
          <path fill="#FBBC05" d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.07H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.93l2.85-2.22.81-.62z" />
          <path fill="#EA4335" d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.07l3.66 2.84c.87-2.6 3.3-4.53 6.16-4.53z" />
        </svg>
      </div>
    );
  }

  if (key.includes('github')) {
    return (
      <div className={`flex items-center justify-center bg-[#24292F] text-white shadow-sm ${className}`}>
        <svg viewBox="0 0 24 24" className="h-6 w-6 fill-current" aria-hidden="true">
          <path d="M12 .5C5.65.5.5 5.65.5 12c0 5.08 3.29 9.39 7.86 10.91.58.11.79-.25.79-.55v-2.16c-3.2.7-3.87-1.36-3.87-1.36-.52-1.33-1.28-1.69-1.28-1.69-1.05-.72.08-.7.08-.7 1.16.08 1.77 1.19 1.77 1.19 1.03 1.76 2.7 1.25 3.36.96.1-.75.4-1.25.73-1.54-2.55-.29-5.24-1.28-5.24-5.68 0-1.25.45-2.28 1.18-3.08-.12-.29-.51-1.46.11-3.04 0 0 .97-.31 3.16 1.18a10.95 10.95 0 0 1 5.76 0c2.2-1.49 3.16-1.18 3.16-1.18.62 1.58.23 2.75.11 3.04.74.8 1.18 1.83 1.18 3.08 0 4.41-2.69 5.39-5.25 5.67.41.36.78 1.06.78 2.14v3.17c0 .31.21.67.8.55A11.51 11.51 0 0 0 23.5 12C23.5 5.65 18.35.5 12 .5z" />
        </svg>
      </div>
    );
  }

  if (key.includes('wikipedia')) {
    return (
      <div className={`flex items-center justify-center bg-white text-[#0F172A] shadow-sm ring-1 ring-slate-200 dark:ring-slate-700 ${className}`}>
        <span className="font-serif text-xl font-bold tracking-tight">W</span>
      </div>
    );
  }

  if (key.includes('reddit')) {
    return (
      <div className={`flex items-center justify-center bg-[#FF4500] text-white shadow-sm ${className}`}>
        <svg viewBox="0 0 24 24" className="h-6 w-6 fill-current" aria-hidden="true">
          <path d="M12 0A12 12 0 0 0 0 12a12 12 0 0 0 12 12 12 12 0 0 0 12-12A12 12 0 0 0 12 0zm5.01 4.74a1.5 1.5 0 0 1 1.5 1.5 1.5 1.5 0 0 1-1.5 1.5 1.5 1.5 0 0 1-1.45-1.13l-2.16-.45-.72 3.41c1.82.06 3.47.61 4.68 1.46a1.75 1.75 0 1 1 2.04 2.83c.03.22.05.45.05.68 0 3.04-3.36 5.51-7.5 5.51s-7.5-2.47-7.5-5.51c0-.23.02-.46.05-.68a1.75 1.75 0 1 1 2.04-2.83c1.21-.85 2.86-1.4 4.68-1.46l.81-3.85a.44.44 0 0 1 .52-.34l2.58.55a1.5 1.5 0 0 1 1.38-.89zM8.5 13a1.25 1.25 0 1 0 0 2.5 1.25 1.25 0 0 0 0-2.5zm7 0a1.25 1.25 0 1 0 0 2.5 1.25 1.25 0 0 0 0-2.5zm-6.43 4.2a.44.44 0 0 0-.02.62c.77.77 2.04 1.13 2.95 1.13s2.18-.36 2.95-1.13a.44.44 0 1 0-.62-.62c-.57.57-1.53.87-2.33.87s-1.76-.3-2.33-.87a.44.44 0 0 0-.6 0z" />
        </svg>
      </div>
    );
  }

  if (key.includes('duckduckgo')) {
    return (
      <div className={`flex items-center justify-center bg-[#DE5833] text-white shadow-sm ${className}`}>
        <svg viewBox="0 0 24 24" className="h-6 w-6 fill-current" aria-hidden="true">
          <path d="M12 2a7 7 0 0 0-7 7c0 1.4.4 2.7 1.1 3.8L7.5 22h9l1.4-9.2A7 7 0 0 0 12 2zm-2 7a1 1 0 1 1 0 2 1 1 0 0 1 0-2zm4.5 3.6c-.8.4-1.8.6-2.8.6-.5 0-.7-.6-.2-.9 1.1-.7 2.4-1 3.6-.8.6.1.3.7-.6 1.1z" />
        </svg>
      </div>
    );
  }

  if (key.includes('instagram')) {
    return (
      <div className={`flex items-center justify-center bg-gradient-to-tr from-[#F58529] via-[#DD2A7B] to-[#515BD4] text-white shadow-sm ${className}`}>
        <svg viewBox="0 0 24 24" className="h-6 w-6 fill-none stroke-current" strokeWidth="2" aria-hidden="true">
          <rect x="3" y="3" width="18" height="18" rx="5" />
          <circle cx="12" cy="12" r="4" />
          <circle cx="17.5" cy="6.5" r="1" fill="currentColor" stroke="none" />
        </svg>
      </div>
    );
  }

  if (key.includes('vercel')) {
    return (
      <div className={`flex items-center justify-center bg-[#090D16] text-white shadow-sm ring-1 ring-white/15 ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5 w-5 fill-current" aria-hidden="true">
          <path d="M12 3l10 18H2L12 3z" />
        </svg>
      </div>
    );
  }

  if (key.includes('render')) {
    return (
      <div className={`flex items-center justify-center bg-[#0E1320] text-white shadow-sm ring-1 ring-white/15 ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5 w-5 fill-current" aria-hidden="true">
          <path d="M18.2 3c-2.6 0-4.8 1.9-5.2 4.4-.5 2.7-2.8 4.6-5.5 4.6H5v9h6v-3.5c0-1.9 1.5-3.5 3.4-3.5h3.8c3 0 5.3-2.5 5.3-5.5S21.2 3 18.2 3z" />
        </svg>
      </div>
    );
  }

  if (key.includes('netlify')) {
    return (
      <div className={`flex items-center justify-center bg-[#061822] text-[#00D1C1] shadow-sm ring-1 ring-[#00D1C1]/30 ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5.5 w-5.5 fill-none stroke-current" strokeWidth="2" aria-hidden="true">
          <path d="M12 2l10 10-10 10L2 12 12 2z" />
          <path d="M7 12h10M12 7v10" />
        </svg>
      </div>
    );
  }

  if (key.includes('discord')) {
    return (
      <div className={`flex items-center justify-center bg-[#5865F2] text-white shadow-sm ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5.5 w-5.5 fill-current" aria-hidden="true">
          <path d="M20.3 4.4A19.8 19.8 0 0 0 15.4 3l-.6 1.2a18.2 18.2 0 0 0-5.6 0L8.6 3a19.7 19.7 0 0 0-4.9 1.5C.6 9.1-.2 13.7.2 18.2a20 20 0 0 0 6 3l1.3-2.1a13 13 0 0 1-2-.9l.5-.4a14 14 0 0 0 12 0l.5.4c-.6.4-1.3.7-2 .9l1.3 2.1a20 20 0 0 0 6-3c.5-5.2-.8-9.7-3.5-13.8zM8.7 15.5c-1.2 0-2.1-1.1-2.1-2.4s.9-2.4 2.1-2.4 2.1 1.1 2.1 2.4-.9 2.4-2.1 2.4zm6.6 0c-1.2 0-2.1-1.1-2.1-2.4s.9-2.4 2.1-2.4 2.1 1.1 2.1 2.4-.9 2.4-2.1 2.4z" />
        </svg>
      </div>
    );
  }

  if (key.includes('telegram')) {
    return (
      <div className={`flex items-center justify-center bg-[#26A5E4] text-white shadow-sm ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5.5 w-5.5 fill-current" aria-hidden="true">
          <path d="M21.9 4.3c.2-.9-.6-1.6-1.5-1.3L2.8 9.8c-.9.3-.8 1.6.1 1.9l4.5 1.4 1.7 5.3c.2.7 1.1.9 1.6.4l2.5-2.5 4.7 3.4c.7.5 1.7.1 1.9-.7l2.1-14.7zM8.7 12.6l9.6-6-7.6 7.4-.3 3.2-1.7-4.6z" />
        </svg>
      </div>
    );
  }

  if (key.includes('whatsapp')) {
    return (
      <div className={`flex items-center justify-center bg-[#25D366] text-white shadow-sm ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5.5 w-5.5 fill-current" aria-hidden="true">
          <path d="M12 2a10 10 0 0 0-8.6 15L2 22l5.2-1.4A10 10 0 1 0 12 2zm5.5 14.1c-.2.6-1.3 1.2-1.8 1.2-.5.1-1 .2-3-.6-2.4-.9-3.9-3.4-4-3.6-.1-.2-1-1.3-1-2.5s.6-1.8.8-2c.2-.2.5-.3.7-.3h.5c.2 0 .4 0 .6.4.2.5.7 1.7.8 1.8.1.1.1.3 0 .5l-.4.5c-.1.1-.2.3-.1.5.2.3.7 1.1 1.4 1.8 1 .9 1.8 1.2 2.1 1.3.2.1.4.1.5-.1l.6-.7c.2-.2.4-.2.6-.1.2.1 1.4.7 1.6.8.2.1.4.2.4.3.1.1.1.6-.1 1.2z" />
        </svg>
      </div>
    );
  }

  if (key.includes('facebook')) {
    return (
      <div className={`flex items-center justify-center bg-[#1877F2] text-white shadow-sm ${className}`}>
        <svg viewBox="0 0 24 24" className="h-5.5 w-5.5 fill-current" aria-hidden="true">
          <path d="M13.5 21v-8h2.7l.4-3h-3.1V8.1c0-.9.3-1.5 1.6-1.5h1.6V3.9c-.3 0-1.3-.1-2.5-.1-2.5 0-4.2 1.5-4.2 4.3V10H7.3v3H10v8h3.5z" />
        </svg>
      </div>
    );
  }

  if (key.includes('cricbuzz')) {
    return (
      <div className={`flex items-center justify-center bg-[#009270] text-white font-display text-sm font-extrabold shadow-sm ${className}`}>
        CB
      </div>
    );
  }

  return (
    <div
      className={`flex items-center justify-center text-white font-display text-lg font-bold shadow-sm ${className}`}
      style={{ backgroundColor: fallbackColor }}
    >
      {name.trim().charAt(0).toUpperCase() || 'W'}
    </div>
  );
}
