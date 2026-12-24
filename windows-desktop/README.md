# TurboBrowser for Windows (Standalone Desktop App)

This folder is **100% independent** from the Android APK (`android-project/`). You can copy this folder + `.github/workflows/build-windows-exe.yml` into its own repository anytime.

## Features
- **Isolated Multi-Account Spaces** (`Account 1`, `Account 2`, `Account 3`, `Other`, or custom accounts) — separate cookies and logins per space (`persist:<profileId>`)
- **Persistent Open Tabs** — tabs remain open even after closing TurboBrowser (private tabs are never saved)
- **Live Background Tabs** — WhatsApp Web, Gmail, Telegram, Discord, and OTP pages stay active in the background
- **Hold & Drag Reordering** — drag any app icon left/right inside its account row
- **Top-Left Edit Mode (Pencil)** — tap apps in Edit Mode to edit or remove them
- **Dedicated Tab per Shortcut** — Back returns cleanly to Home instead of jumping into another app's history
- **Recents Carousel + Mini-Strip + Live Preview Checkbox**
- **Built-in Ad & Tracker Shield, Pop-up Blocker, Desktop/Mobile UA Toggle, Bookmarks, History & PIN App Lock**

## Build `.exe`
- **Automatic (GitHub Actions):** Push changes inside `windows-desktop/` to GitHub → **Actions → Build TurboBrowser Windows EXE → Artifacts → `TurboBrowser-Windows-EXE`** (download either the installer `.exe` or portable `.exe`).
- **Local:**
  ```bash
  cd windows-desktop
  npm install
  npm start        # Run locally
  npm run build:win # Build Windows .exe files into dist/
  ```
