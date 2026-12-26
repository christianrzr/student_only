# Student Assistant

Native Kotlin, local-first. No backend.

## Build
- **GitHub:** push this folder to a repo. The `Build` workflow runs the tests and uploads `app-debug.apk`.
- **Android Studio:** use a current release that supports AGP 9.5, open the folder, install SDK 37.1, run.

## Status
| Part | State |
|---|---|
| `:core` (commands, task summary) | Compiled and unit-tested |
| `:app` (Compose, Room, Hilt) | **Written, never compiled.** Run the build first |

Milestone 1 includes navigation, light/dark theme, dashboard, tasks, notes, chat with history,
and a few offline commands (add task, list what's due).
Not included: cloud AI, reminders/alarms, Messenger import, Classroom, local LLM.

## Layout
- `core/` plain Kotlin, no Android: models, command parsing, replies
- `app/.../data` Room entities, DAOs, repositories, Hilt module
- `app/.../ui` Compose screens and ViewModels

## Plan
1. Foundation (this; needs a green build)
2. `AiProvider` + NVIDIA Nemotron, Keystore-encrypted user key, streaming, model picker, Markdown
3. Validated actions, confirmation cards, reminders and alarms
4. Full offline NLP (English, Taglish, Bisaya)
5. Share intent, notification listener, Classroom sync
6. Classification, extraction, summaries, duplicates
7. Privacy controls, data deletion, instrumented tests, release signing

Each schema change needs a Room migration. Commit `app/schemas/` after the first build.

## Risks and setup you'll need
- **Nemotron:** an NVIDIA API Catalog key. Free quota is for experimentation, not production.
- **Classroom:** a Google Cloud project with an OAuth Android client (package `com.zeo.studentassistant` + signing SHA-1).
  Classroom scopes can require Google verification, and a school admin can block third-party apps.
- **Messenger:** no official API for personal chats. Only shared text and notification contents.
- **Local LLM:** depends on device RAM and heat. Benchmark on a real phone before claiming support.
