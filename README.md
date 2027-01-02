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
