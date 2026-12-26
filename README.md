# Student Assistant

Native Kotlin, local-first. No backend.

## Build
- **GitHub:** push this folder to a repo. The `Build` workflow runs the tests and uploads `app-debug.apk`.
- **Android Studio:** use a current release that supports AGP 9.5, open the folder, install SDK 37.1, run.

## Status
| Part | State |
|---|---|
| `:core` (commands, task summary, Classroom models) | Unit-tested in CI |
| `:app` (Compose, Room v2, Hilt, Classroom OAuth, Settings) | **Needs CI/Android Studio build verification** |

Included: navigation, light/dark theme, dashboard, tasks, notes, chat with history, offline commands,
Google Classroom OAuth 2.0 sync (classes, announcements, assignments/classwork, materials, submission status/grades, topics),
and a Settings screen with Android Keystore-encrypted API key storage (NVIDIA Nemotron, Gemini, OpenAI-compatible, Google Cloud API key, optional OAuth Client ID).
Not yet wired: cloud AI chat calls/streaming, reminders/alarms, Messenger share/notification import, local LLM.

## Layout
- `core/` plain Kotlin, no Android: models, command parsing, replies
- `app/.../data` Room entities & migration, Keystore settings store, Google OAuth (`AuthorizationClient`), Classroom REST API client, repositories, Hilt module
- `app/.../ui` Compose screens (`Home`, `Inbox`, `Tasks`, `Notes`, `Chat`, `Settings`) and ViewModels

## Google Classroom OAuth Setup
1. In Google Cloud Console, enable the **Google Classroom API**.
2. Configure the OAuth consent screen and add the read-only scopes shown in the app's **Settings → OAuth setup details**.
3. Create an **Android** OAuth 2.0 Client ID using:
   - Package name: `com.zeo.studentassistant`
   - Signing SHA-1: copy it directly from **Settings → OAuth setup details** inside the app.
4. Open the **Inbox** tab (or **Settings**) and tap **Connect Google Classroom**.

Each schema change needs a Room migration (`MIGRATION_1_2` added for Classroom tables). Commit `app/schemas/` after the first build.

## Risks and setup you'll need
- **Nemotron:** an NVIDIA API Catalog key. Free quota is for experimentation, not production.
- **Classroom:** a Google Cloud project with an OAuth Android client (package `com.zeo.studentassistant` + signing SHA-1).
  Classroom scopes can require Google verification, and a school admin can block third-party apps.
- **Messenger:** no official API for personal chats. Only shared text and notification contents.
- **Local LLM:** depends on device RAM and heat. Benchmark on a real phone before claiming support.
