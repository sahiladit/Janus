# Janus

**Software that adapts to you.**

Janus is a cross-platform adaptive agentic assistant that understands requests, combines trusted device capabilities and renders functional native interfaces. Android and Windows are initial targets; macOS is the development/test agent.

## Status — v0.6.0 / Sprint 6A

- Native Kotlin/Compose Android controller with separate device chat threads.
- Grey light/dark appearance, large readable controls and persistent appearance preferences.
- Groq-backed conversational replies and capability-aware UI proposals.
- Existing Sprint 5 planner retained; exact shortcuts and direct action buttons still work locally.
- Real macOS TextEdit, Calculator and Calendar launch, device status, storage and system info; Windows simulator.
- PostgreSQL task/permission storage, authenticated HTTP/WebSocket transport.
- Persistent workspaces and durable chat history are not implemented yet.

## Architecture

```mermaid
flowchart TD
    A[Android device chat and Compose renderer] --> B[FastAPI backend]
    B --> C[Groq chat planner]
    C --> B
    B --> D[Trusted capability and permission registry]
    D --> E[Task orchestrator]
    E --> F[Python macOS test agent or Windows simulator]
    F --> E
    E --> A
    B --> G[(PostgreSQL)]
```

AI replies propose controls; only a user-tapped control or an exact supported local command submits a task. Device executors validate action parameters independently. No generated executable code or shell commands.

## Setup (existing Apple Silicon Mac installation)

Use the existing Janus project directory, Python virtual environment, Docker configuration and Android Studio project. PostgreSQL remains `projectone` with user `projectone`, host port `5433` and container port `5432`. Do not reset the database or overwrite existing credentials.

Backend `.env` contains the existing `POSTGRES_PASSWORD`, `DATABASE_URL` and `ONE_API_KEY`. For new Groq device chat, set `GROQ_API_KEY` and `JANUS_CHAT_MODEL` to your working model ID (alternatively existing `GROQ_MODEL` or `JANUS_AI_MODEL`). Keep these values out of Git and Android. The model must support Groq JSON Object Mode. See https://console.groq.com/docs/structured-outputs. The existing Sprint 5 planner file is not replaced.

### Terminal 1 — backend

```bash
source .venv/bin/activate
set -a; source .env; set +a
docker compose up -d --wait
python -m pytest -q
python -m uvicorn backend.app.main:create_app --factory --host 127.0.0.1 --port 8000
```

### Terminal 2 — agent

```bash
source .venv/bin/activate
set -a; source .env; set +a
python mac_agent.py
```

For a simulated Windows device, run `python -m windows_agent.simulator` in another terminal with the same environment. No real Windows execution occurs.

### Terminal 3 — Android build and connection

```bash
cd android_app
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:installDebug
adb devices
adb reverse tcp:8000 tcp:8000
adb shell dumpsys package com.janus.mobile | grep -E 'versionName=|versionCode='
adb shell am force-stop com.janus.mobile
adb shell am start -n com.janus.mobile/.MainActivity
cd ..
```

Physical phone: enable USB debugging and select USB connection in Janus (`127.0.0.1:8000` via adb reverse). Emulator: leave USB off (`10.0.2.2:8000`). Enter `ONE_API_KEY` only. Select an online device to open its conversation. Use Settings for display name, graphite appearance, theme and offline visibility.

## Capabilities

| Task | Action | Default | Device |
|---|---|---|---|
| Open TextEdit | open_application | allowed | macOS test agent |
| Open Notepad | open_application | allowed | Windows simulator |
| Device status | get_device_status | denied | both |
| Open Calculator | open_calculator | denied | macOS |
| Open Calendar | open_calendar | denied | macOS |
| Check storage | get_storage_status | denied | macOS |
| System information | get_system_info | denied | macOS |

Grant only the capabilities you want the selected agent to use. From a Terminal with `.env` loaded (while the agent runs):

```bash
python capability_demo.py --platform macos-test list
python capability_demo.py --platform macos-test grant open_calculator
python capability_demo.py --platform macos-test grant open_calendar
python capability_demo.py --platform macos-test grant get_storage_status
python capability_demo.py --platform macos-test grant get_system_info
```

`revoke` removes access. Permissions are per registered device ID; current agents register anew on restart. Use `--device-id` before the subcommand when multiple matching agents are online. Refresh the Android chat after grants. All four new tasks require empty parameters. Calendar opens the application only, not event data. Storage reports free/total GiB on the home volume.

## Chat examples

- `Hello, what can you do?` — conversational Groq reply.
- `I need to calculate something.` — suggested Calculator control if allowed; tap to run.
- `Open Calculator` — direct local shortcut if permitted.
- `Check storage` — actual result in chat.
- `What does that mean?` — follow-up on recent selected-device context, including task results.
- `Open my development workspace` — local template rendered inline.
- `Create a compact panel for checking my Mac's storage and opening Calculator.` — AI-generated controls if both allowed.

Switch devices using the Devices button; chat threads are separate for the current session. Actions shows supported controls without calling Groq. Results are actual agent reports, not model-generated claims. If an action has not completed, use Check status instead of resubmitting.

## API and project structure

`http://127.0.0.1:8000/docs` while the backend runs. Existing endpoints are retained: `/health`, `/devices`, `/devices/{id}/capabilities`, `/devices/{id}/interface`, `/devices/{id}/permissions/{action}`, `/intelligence/plan`, `/tasks`, `/tasks/{id}`, and `/ws/device/{id}`. New authenticated `POST /intelligence/chat` accepts `device_id` and up to 12 messages (role `user` or `assistant`, content up to 1000 characters) and returns `message` and optional `interface`.

```text
Janus/
  backend/app/intelligence/  # existing planner + device_chat.py
  backend/app/capabilities/  # discovery
  backend/app/permissions/   # authorization
  backend/app/ui_engine/     # native UI specifications
  android_app/               # Kotlin, Compose, device chats
  shared/                    # capabilities and JSON schemas
  windows_agent/             # simulator
  mac_agent.py               # real macOS test executor
  tests/                     # backend tests
  docs/                      # sprint notes
  compose.yaml               # local PostgreSQL
```

## Testing and limitations

28 Python tests passed on SQLite; Groq requests and GUI launches were mocked. 11 standalone Kotlin model/context checks passed. Run the full Gradle build/JUnit tests, physical-device UI, live Groq calls and PostgreSQL tests on the Mac. Actual Windows testing remains pending.

The API key is held in Android memory; local debug build only. Do not expose the backend to the internet. Custom cloud chat sends recent selected-device messages, permitted capability definitions, platform/online state and recent task results to Groq; do not include secrets. Chat history is session-only; disconnecting or terminating the app clears it. Device IDs change on agent restart, so a new registration is a new chat. No production identity, encryption over remote networks, autonomous multistep execution or saved workspaces yet.

## Roadmap

Sprints 1–5: core foundation, capabilities, native Android, dynamic UI and cloud intelligence. Sprint 6A: chat-first interface and expanded device operations. Sprint 6B: persistent workspaces and durable continuity. Later: bidirectional execution, contextual intelligence, reliability/security and private beta.
