# FRIDAY AI

Android voice assistant project.

Planned features:
- Telugu and English voice input
- AI question answering
- App launching
- Reminders
- User-controlled phone automation

Status: Initial project setup. Android implementation and APK build pending.

## Phase 7 — Social media voice controls

Added guarded voice-command routing for Instagram and YouTube:
- Instagram keyword search and profile opening
- Instagram Reels next/previous navigation
- Confirm-before-action Instagram and YouTube like/save controls
- Instagram comments navigation where a unique accessible control is available
- YouTube media play, pause, next, and previous commands
- AI-assisted Instagram caption and hashtag drafts (draft only; no publishing)
- Open Instagram post flow; final publishing remains manual

These controls depend on installed app versions and Android Accessibility/media-session support. They require device testing; the build does not imply that every social UI action works on every phone.


## Phase 6 — Background Agent and Universal App Control

- Persistent task queue with task status, pause/resume, cancellation, timeout handling, interrupted-task recovery, and manual retry of failed tasks.
- Foreground task service with progress and queue-completion notifications. Android may restrict or stop background work; pending tasks are persisted and resume when FRIDAY is reopened.
- Accessibility commands: uniquely labelled tap/click, scroll up/down/left/right, Back and Home. Existing app launch, search and text-entry routes remain available through earlier phases.
- Battery status and notification read-aloud quiet/resume controls.
- Notification reading and confirmation-based smart replies, task reminders, and daily briefing scheduling are provided by existing FRIDAY components.

Required user setup: enable FRIDAY Accessibility for screen actions and Notification Access for notification reading/reply suggestions. Android does not permit unrestricted control of every app or guaranteed background execution.


## Phase 8 — Daily Life Intelligence

- Save, list and clear local notes with voice or typed commands.
- Read the saved daily schedule, ask for the next upcoming task, and view a compact daily dashboard.
- Notes remain on-device in app-private preferences; no cloud sync is implied.

Commands include: "save note ...", "show notes", "my plan for today", "what is my next task", and "daily dashboard".

## Phase 9 — Developer Mode and Final Integration

- Added system/app diagnostics, recent activity-log viewing, and an Android share-sheet flow to export diagnostic text.
- Existing Developer Mode continues to report permissions, accessibility and notification access, battery-optimization state, and whether an AI provider key is configured. Keys themselves are never included in exported text.
- Sharing is always user initiated; review the text in Android's share sheet before sending it.

Commands include: "show system info", "show activity logs", "export activity logs", and "open diagnostics".

These phases are integrated into the MainActivity command router. Build and device validation are still required; Android permissions, installed apps, provider availability, and OS background restrictions affect runtime behavior.


### Natural-language task chaining: image download and lock-screen wallpaper
FRIDAY's Gemini planner can map a compound request into validated steps, download and verify a first matching image result, then apply the latest verified image to the lock screen. Android/device testing is still required; image ranking is a basic first-result implementation, not a guarantee of subjective "best" image selection.

Build verification trigger: final natural-language wallpaper task-chain wiring.
