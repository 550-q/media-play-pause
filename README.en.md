# Media Play-Pause

[English](README.en.md) | [简体中文](README.md)

A tiny one-tap **play/pause** utility for Android head units and launchers. There is a single icon on your desktop; tapping it toggles the currently playing track without opening any UI.

It targets one specific situation: **on some aftermarket (non-OEM) head units, the key-learning / steering-wheel-mapping settings offer actions like "volume up/down", "previous/next track", "mute" or "launch an app" and so on — but no "play/pause".** Point that action at this app. Pressing the wheel button launches it, it toggles playback within milliseconds and exits immediately, so it feels like a native media key.

- Package: `com.patest.playpause`
- Version: 2.19 (versionCode 23)
- Size: ~206 KB
- Min SDK: Android 5.0 (API 21), targetSdk 29
- No third-party libraries, no network, no accounts

<p align="center">
  <img src="docs/screenshots/settings-top.png" width="300" alt="Settings: first-run checklist and 7-tap hint">
</p>

---

## The problem it solves

The core case is simple: **on some third-party head units the steering-wheel buttons cannot control playback directly.** Not every unit is like this — it shows up on a portion of third-party models.

On some third-party **aftermarket (non-OEM)** head units, the key-learning / steering-wheel-mapping settings offer actions like "volume up/down", "previous/next track", "mute", "answer/end call" or "launch an app", but no "play/pause" media action. The steering-wheel play button is then dead weight, and you have to open the player UI to pause.

---

## How it works

A tap (or a launch from the steering-wheel action) is treated as one trigger. The app then sends a play/pause command through one of four channels — whichever works on your device:

| Channel | How it works | When to use |
|---|---|---|
| Active session | Finds the active media session via `MediaSessionManager.getActiveSessions()` and calls `TransportControls.play/pause` | Most players (NetEase Cloud Music, QQ Music, Kugou, local players) |
| Media key broadcast | Broadcasts `KEYCODE_MEDIA_PLAY_PAUSE` | Older players that only respond to media keys |
| Poweramp command | Sends Poweramp's `API_COMMAND` broadcast with `cmd=1` | Poweramp on head units (tested with build-1031-uni) |
| Target app | Matches the active session by package name; prefers `play/pause`, falls back to dispatching a media-key event | Control exactly one player and never touch others |

<p align="center">
  <img src="docs/screenshots/settings-channels.png" width="300" alt="Settings: channel selection, notification access and test buttons">
</p>

Single tap and double tap can use different channels — e.g. single tap = active session (pause anything), double tap = Poweramp.

The app is also deliberately invisible: the launcher entry uses a no-window theme and finishes immediately, the toggle is dispatched on a static handler so it survives activity teardown, and repeated presses are de-duplicated within 120 ms.

---

## Install and setup

1. Download the APK from Releases and install it. One icon named **Media Play-Pause** appears; it has no UI.
2. Open settings: **tap the icon 7 times**, or pin the "Media Play-Pause Settings" shortcut from the settings page.
3. Grant **notification access** to the app (required to read media sessions on Android 5.0+), then use the two test buttons to check which channel works on your device.
4. On your head unit, map the steering-wheel button to "launch app → Media Play-Pause".

The first launch after a fresh install or an update opens the settings page once instead of toggling playback.

---

## Features

- Single tap, or single + double tap with separate channels.
- Four channels with per-channel hints.
- App picker: lists players that expose a `MediaBrowserService`, previously chosen apps and currently playing apps; search by name / package / initial letter, plus a pinyin index on the right. "Show all apps" switches to the full list.
- Gesture log (40 lines, collapsible, auto-scrolls to the latest entry) and an optional diagnostic log (`diag.log`, 300 KB cap).
<p align="center">
  <img src="docs/screenshots/settings-logs.png" width="300" alt="Settings: desktop entry and gesture log">
</p>

- Failure banner only when something fails — states the reason (no app selected, no session, no active session for that app), auto-dismisses in 5 s, tap anywhere to close. Success is silent.
- Built-in help page, opened from the "?" button in the settings header.

---

## Permissions and privacy

| Permission | Why |
|---|---|
| `MEDIA_CONTENT_CONTROL` | Read active media sessions (system-level permission) |
| Notification listener access | Required by Android to read media sessions from a normal app |

No other permissions are requested: no network, no storage, no location, no contacts, no analytics, no ads. The notification listener is used only for `getActiveSessions()` — notification content is never read or uploaded. All settings and logs stay on the device and are cleared on uninstall.

---

## Known limitations

- The **media-key channel** is frequently intercepted by the head unit's MCU, so only the built-in player reacts. This is a system-level behavior; use the active-session or target-app channel instead.
- The **target-app channel** requires the target player to already have an active media session. The app never launches the player in the background just to toggle playback.
- **Pinned shortcuts** are affected by vendor permissions (MIUI / HyperOS add a non-standard "create desktop shortcut" permission). When it fails, tapping the icon 7 times still opens settings.
- The settings page cannot open itself automatically after an update (Android 10+ restricts background activity starts), so it opens on the first tap after updating.
- Running two separate app icons from one package is not viable — some launchers treat an `activity-alias` as the only entry point and replace the main icon.

---

## Build from source

Requires Android SDK (build-tools 34.0.0, platforms/android-34) and **JDK 17** (JDK 21 breaks d8 8.2.2).

```bash
cd 源码
bash build.sh    # outputs ../APK/媒体播停.apk (git-ignored)
```

You need your own signing keystore — none is shipped in this repository. Generate one with `keytool -genkeypair`, or point the `KEYSTORE` environment variable at an existing file.

Pipeline: `aapt2 compile` → `aapt2 link` → `javac` → `d8` → package dex → `zipalign` → `apksigner`. Update the version in two places: `versionCode/versionName` in `AndroidManifest.xml` and `--version-code/--version-name` in `build.sh`.

Notes for contributors:

- `Main` uses `Theme.NoDisplay` with no window and **must call `finish()` inside `onCreate()`**, otherwise Android throws `did not call finish() prior to onResume()` and tapping the icon does nothing.
- `RadioButton` ids inside `RadioGroup`s must be globally unique, otherwise view-state restore after rotation crosses groups and writes back the wrong config.
- The settings activity uses its own `taskAffinity`; the main entry closes any leftover settings activity so it does not surface after pressing Home.

---

## Development note

The code and documentation were written by the author with AI assistance; requirements, on-device debugging and acceptance testing were done by the author. Every channel has been verified on an Android 9 head unit and an Android 14 phone. Issues and corrections are welcome.

## License

MIT — see `LICENSE`.
