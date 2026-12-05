# Janus 2.0

**Software that adapts to you.**

Version 0.6.1 · Sprint 6B · Local development build

Janus is a cross-platform adaptive agentic assistant. Chat with a device, execute permissioned tasks, and receive native functional interfaces generated around your intent. The initial product targets remain Android and Windows; macOS is the temporary real execution test platform.

## Current features

- Kotlin / Jetpack Compose Android app with separate device conversations, larger readable type, silver light surfaces and graphite dark mode.
- Python FastAPI backend, PostgreSQL task history, authenticated device WebSockets and shared capability schemas.
- Groq-backed conversation and validated dynamic interface proposals. Existing Sprint 5 planner remains unchanged.
- Persistent local Android chat sessions and stable agent registration on restart.
- Real macOS app launches, system/storage inspection, TextEdit document creation, single all-day Calendar events, VS Code folder launch, new project folders/files and locally reviewed Python execution.
- Windows simulator (not real Windows automation yet).

## Architecture

```text
Android (Kotlin + Compose)
    | HTTP (local USB/ADB reverse or emulator)
FastAPI + Groq chat planner + validation + permissions
    | PostgreSQL                | authenticated WebSocket
    | task and device records   v
    +------------------------ Python device agent
                                | approved native operations
                                v
                           macOS test / Windows simulator
```

AI proposes typed arguments and native controls. It cannot grant itself permissions or execute during planning. The user reviews parameterized actions, taps confirmation, and receives actual results from the agent. Exact allowlisted shortcuts retain direct execution.

## Existing development configuration

| Setting | Value |
|---|---|
| Database and role | `projectone` |
| Host PostgreSQL port | `5433` (container `5432`) |
| Backend | `127.0.0.1:8000` |
| Physical Android | USB / ADB reverse `http://127.0.0.1:8000` |
| Emulator | `http://10.0.2.2:8000` |
| AI provider | Groq; existing model and key |

Preserve `.env`, Docker volumes, database configuration and your existing Groq planner. The `.env` file is private; never commit it or paste credentials into chat. `ONE_API_KEY` authenticates the Android app; Groq credentials remain on the backend.

## Upgrade from working Sprint 6A

From the Janus root, after stopping the backend and agent:

```bash
git check-ignore .env
git status
# Save your current working source before updating.
unzip ~/Downloads/janus-sprint-6b.zip -d ~/Downloads
git apply --check ~/Downloads/janus-sprint-6b/janus-sprint-6b.patch
git apply ~/Downloads/janus-sprint-6b/janus-sprint-6b.patch
cp ~/Downloads/janus-sprint-6b/README.md README.md
source .venv/bin/activate
python -m pytest -q
```

Stop if the patch check fails. The patch is based on the distributed Sprint 6A source, not on unpublished changes on your Mac. It does not touch `backend/app/intelligence/planner.py` or Docker configuration.

## Configure coding and Calendar

Create a dedicated test workspace, separate from Janus:

```bash
mkdir -p "$HOME/JanusWorkspace"
nano .env
```

Add these settings (shell-expandable values, not literal placeholders):

```dotenv
JANUS_WORKSPACE_ROOT="$HOME/JanusWorkspace"
JANUS_CALENDAR_NAME=Janus
```

Create a writable calendar called Janus in the Calendar app. Keep all existing `GROQ_API_KEY`, `JANUS_CHAT_MODEL` (or `GROQ_MODEL` / `JANUS_AI_MODEL`) and database settings. Install VS Code if needed. Grant macOS Automation access to TextEdit and Calendar when prompted. Calendar events are one-time all-day events, not annually recurring birthdays. Include a year.

## Run the application

Terminal 1 (from the Janus root):

```bash
source .venv/bin/activate
set -a; source .env; set +a
docker compose up -d --wait
python -m uvicorn backend.app.main:create_app --factory --host 127.0.0.1 --port 8000
```

Terminal 2 (Janus root):

```bash
source .venv/bin/activate
set -a; source .env; set +a
python mac_agent.py
```

The upgraded agent registers once then reuses its local identity. Old device IDs are not migrated. Grant new permissions after the upgraded agent is online.

Terminal 3 (Janus root):

```bash
source .venv/bin/activate
set -a; source .env; set +a
adb reverse tcp:8000 tcp:8000
for action in write_document create_calendar_event open_vscode open_project create_project_folder write_project_file; do
  python capability_demo.py --platform macos-test grant "$action" || break
done
python capability_demo.py --platform macos-test list
```

Grant only actions you want. Revoke individually with `python capability_demo.py --platform macos-test revoke ACTION`. Existing rules from the old device ID do not automatically transfer.

## Build and install Android

```bash
cd android_app
./gradlew :app:testDebugUnitTest :app:assembleDebug
./gradlew :app:installDebug
adb shell dumpsys package com.janus.mobile | grep -E 'versionName=|versionCode='
adb shell am force-stop com.janus.mobile
adb shell am start -n com.janus.mobile/.MainActivity
cd ..
```

Expected installed version: `0.6.1`, version code 7. Select USB connection and use the existing Janus API key. Choose the online Mac agent. Open Settings to select light appearance or graphite dark; open Chats to create or resume conversations.

## Try these prompts

- Write a short thank-you note in a new TextEdit document.
- Create an all-day event titled My Birthday on 17 December 2026.
- Open VS Code.
- Create a folder called hello inside my workspace.
- Open the hello folder in VS Code.
- Create hello/main.py containing Python code that prints Hello from Janus.

Review and confirm each generated action. The generated document stays unsaved until you save it on Mac. Code files are created on disk, never overwritten. Folder paths are relative to the approved workspace.

### Run a locally reviewed Python script

After creating a file, inspect it on your Mac, for example `cat "$HOME/JanusWorkspace/hello/main.py"`. Only approve code you understand and trust. In Terminal 3, set local agent approval in `.env`:

```dotenv
JANUS_RUN_FILE=hello/main.py
JANUS_RUN_SHA256=REPLACE_WITH_ACTUAL_SHA256
```

Get the actual hash using:

```bash
shasum -a 256 "$HOME/JanusWorkspace/hello/main.py"
```

Stop the agent in Terminal 2, reload `.env` and restart `python mac_agent.py`. In Terminal 3 grant `python capability_demo.py --platform macos-test grant run_python_project`. Ask Janus to run `hello/main.py`, review the card, then confirm. The runner checks the configured hash, uses Python `-I`, a reduced environment and a short timeout. It is **not sandboxed**: the approved script has your Mac account's permissions. No arbitrary shell commands, project build systems or background services. Changing the approved script requires a new review and hash.

## Chat history and privacy

Chats are stored in Android private preferences, not the cloud. Up to 100 entries per chat, 20 archived chats per device and 300 task snapshots are retained. Old proposals are stored as inert transcript text, not live buttons. Existing in-memory Sprint 6A chats cannot be recovered after upgrade. Stable agent IDs are saved under `~/.janus/devices/` and must be kept private. Chats can be cleared from the local Chats dialog; PostgreSQL task records are not removed. Groq receives recent selected-device conversation turns, including some task results and proposal content. Avoid sending secrets or sensitive code. Do not expose the local operator API to the public internet.

## Testing and roadmap

The supplied source was tested with SQLite and mocked Groq/macOS scripting, plus actual local Python file creation and standalone Python execution. Full Android compilation and real macOS Automation require the user's hardware. See `docs/sprint-6b.md` for security details and limitations.

Sprints 1–5 established the backend, permissions, Android, dynamic UI and AI. Sprint 6A added device chat; Sprint 6B adds persistent local sessions, stable IDs and advanced Mac tasks. Saved reusable functional workspaces, richer project-aware coding, bidirectional Android/Windows execution, local/network continuity, contextual intelligence, and production security remain forthcoming. Real Windows testing is required before release.
