# JANUS

**Software that adapts to you.**

Cross-platform adaptive agentic intelligence — Janus 2.0

![Version](https://img.shields.io/badge/version-0.4.0-blue) ![Stage](https://img.shields.io/badge/stage-Sprint%204-informational) ![Python](https://img.shields.io/badge/Python-3.12+-3776AB) ![Kotlin](https://img.shields.io/badge/Kotlin-2.1.21-7F52FF)

> Development prototype. Android and Windows are the initial product targets. macOS is currently a development and real-execution test platform; Windows execution is simulated. This is not a production-ready remote control service.

## Overview

Janus is an intent-driven, cross-platform AI assistant designed to combine device and application capabilities into personalized, functional interfaces. Instead of requiring users to navigate separate apps or repeat the same instructions, Janus aims to provide adaptive workspaces that let users interact with their digital environment from any supported device.

Janus 2.0 extends the original cross-device assistant with five pillars:

- **Dynamic UI:** native interfaces rendered from structured JSON specifications.
- **Capability Engine:** standardized, validated device and application actions.
- **Workspaces:** reusable task-specific interfaces (persistent storage planned for Sprint 6).
- **Context Engine:** authorized preferences and project awareness (advanced context planned for Sprint 8).
- **Continuity:** synchronized tasks, interfaces and execution state across devices (full continuity is planned, not implemented).

## Current release — Sprint 4

| Feature | Status |
| --- | --- |
| FastAPI backend, PostgreSQL and authenticated device WebSockets | Implemented |
| Device registry, task execution and permission rules | Implemented |
| Native Android controller over local HTTP | Sprint 3 operational on physical Android |
| JSON interface generation and native Compose renderer | Sprint 4 source implemented; device verification required |
| Personalized greeting, theme and accent | Sprint 4 source implemented |
| Expanded command shortcuts | Sprint 4 source implemented |
| Real TextEdit launch on macOS | Supported by test agent |
| Windows Notepad launch | Simulated only |
| Cloud LLM planning and generated interfaces | Planned, Sprint 5 |
| Persistent workspaces | Planned, Sprint 6 |
| Secure LAN and internet connectivity, actual Windows execution | Planned |

### Design philosophy

Apple-inspired, but built with native Android components: calm colors, generous spacing, rounded surfaces, clear typography and minimal visual noise. Users can set a display name, choose System/Light/Dark appearance, select Blue/Graphite/Sage accents, show or hide offline devices and retain the USB connection preference. Profile settings are stored locally; the API key is memory-only. Offline devices are hidden by default, not deleted.

## Architecture

```mermaid
flowchart TD
    A[Android: Kotlin / Jetpack Compose] -->|Authenticated HTTP| B[Python FastAPI backend]
    B --> C[Dynamic UI template engine]
    C -->|Versioned JSON specification| A
    B --> D[Capability registry]
    D --> E[Permission validation]
    E --> F[Task dispatch]
    F -->|Authenticated WebSocket| G[Windows simulator / macOS test agent]
    G -->|Execution result| B
    B <--> H[(PostgreSQL)]
    B -->|Task status via polling| A
```

The Sprint 4 generator uses deterministic templates. It does not run an LLM or arbitrary generated code. Native UI components bind only to supported actions on the selected device; permission checks remain on the backend and action/parameter validation also occurs on the agent. The future cloud LLM will produce structured plans and interface specifications within this contract.

## Technology stack

| Layer | Technology |
| --- | --- |
| Android | Kotlin 2.1.21, Jetpack Compose, Material 3 |
| Android tooling | JDK 17, AGP 8.7.2, Gradle 8.9, compile/target SDK 35, min SDK 26 |
| Backend | Python 3.12, FastAPI, Uvicorn, SQLAlchemy, Pydantic |
| Database | PostgreSQL 16, Docker Compose |
| Agents | Python, WebSockets, allowlisted OS actions |
| Communication | HTTP for Android; authenticated WebSocket for desktop agents |
| Dynamic UI | Version 1 JSON contract and native Compose renderer |
| Testing | Pytest, Kotlin/JUnit |
| Future AI | Cloud LLM; not yet integrated |

Python and Kotlin remain the two application programming languages. Tooling versions are pinned for this development build, not claims about the latest releases.

## Repository structure

```text
Janus/
├── backend/app/
│   ├── main.py
│   ├── capabilities/          # capability discovery
│   ├── permissions/           # device policy
│   └── ui_engine/
│       └── templates.py       # v1 interface generation
├── windows_agent/
│   └── simulator.py
├── android_app/
│   ├── app/build.gradle.kts
│   └── app/src/main/java/com/janus/mobile/
│       ├── MainActivity.kt
│       ├── agent/             # models, command routing, controller
│       ├── network/           # authenticated API client
│       ├── dynamicui/
│       │   ├── InterfaceSpec.kt
│       │   ├── InterfaceDecoder.kt
│       │   └── DynamicRenderer.kt
│       └── ui/
│           ├── JanusScreen.kt
│           └── Personalization.kt
├── shared/
│   ├── capabilities.py
│   └── schemas/
│       ├── capability.json
│       ├── task.json
│       └── interface.json
├── tests/
├── docs/
│   ├── security.md
│   ├── sprint-2.md
│   └── sprint-4.md
├── mac_agent.py
├── capability_demo.py
├── demo.py
├── compose.yaml
├── requirements.txt
├── .env.example
├── .env                      # local secrets; never commit
└── README.md
```

The original `android/` placeholder may remain; the active Android Studio project is `android_app/`.

## Local setup (Apple Silicon Mac)

### Prerequisites

Python 3.12, Git, Docker Desktop, Android Studio, JDK 17, Android SDK Platform 35, Build Tools 35.0.0, Platform Tools (ADB), and a physical Android device with USB debugging or an ARM64 emulator. For this existing project, reuse the working virtual environment, Gradle wrapper, database volume and credentials.

If dependencies are not installed:

```bash
brew install git python@3.12
brew install --cask docker-desktop android-studio temurin@17
```

Open Docker Desktop and install the Android SDK components using Android Studio's SDK Manager. Configure Java and ADB in your shell as needed:

```bash
export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$PATH:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator"
```

From the Janus root, create the virtual environment only if it does not already exist:

```bash
[ -d .venv ] || python3.12 -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
```

### Database and environment

The product and Docker project are named Janus, while the existing PostgreSQL user and database remain `projectone`.

| Setting | Existing Janus development value |
| --- | --- |
| Docker container | `janus-db-1` |
| Database / user | `projectone` |
| PostgreSQL host port | `5433` |
| PostgreSQL container port | `5432` |
| Backend | `127.0.0.1:8000` |

The original Sprint 1 archive used host port 5432. This README follows the existing Janus configuration using host port 5433. Verify that your `compose.yaml` mapping and `.env` `DATABASE_URL` agree; do not change a working configuration.

Example (placeholders only; **do not overwrite existing credentials**):

```dotenv
POSTGRES_PASSWORD=YOUR_EXISTING_DATABASE_PASSWORD
ONE_API_KEY=YOUR_EXISTING_LOCAL_API_KEY
DATABASE_URL=postgresql+psycopg://projectone:YOUR_EXISTING_DATABASE_PASSWORD@127.0.0.1:5433/projectone
```

For a fresh checkout with no existing database volume or `.env`, use the following once, after confirming the host port is 5433:

```bash
python - <<'PY'
from pathlib import Path
import secrets
p = Path('.env')
if not p.exists():
    password = secrets.token_hex(20)
    p.write_text(
        f'POSTGRES_PASSWORD={password}\n'
        f'ONE_API_KEY={secrets.token_hex(32)}\n'
        f'DATABASE_URL=postgresql+psycopg://projectone:{password}@127.0.0.1:5433/projectone\n'
    )
    p.chmod(0o600)
PY
```

For an existing PostgreSQL volume, preserve the original database password. Never commit `.env`, publish API keys or delete database volumes to perform a routine upgrade.

## Run Janus

Use three separate Terminal tabs, all starting in the Janus root. Keep the backend and agent running simultaneously.

### Terminal 1 — Database and backend

```bash
source .venv/bin/activate
set -a; source .env; set +a
docker compose up -d --wait
python -m uvicorn backend.app.main:create_app --factory --host 127.0.0.1 --port 8000
```

API documentation: <http://127.0.0.1:8000/docs>.

### Terminal 2 — Device agent

```bash
source .venv/bin/activate
set -a; source .env; set +a
python mac_agent.py
```

For the Windows simulation instead, stop the Mac agent and run:

```bash
python -m windows_agent.simulator
```

The Mac agent launches TextEdit using an allowlisted native OS command; the Windows simulator never launches a real Windows application.

### Terminal 3 — Android build and connection

```bash
source .venv/bin/activate
set -a; source .env; set +a
curl http://127.0.0.1:8000/health
curl -i http://127.0.0.1:8000/devices -H "Authorization: Bearer $ONE_API_KEY"
```

Build and install the upgraded app from the existing Android project with one target device attached:

```bash
cd android_app
./gradlew :app:testDebugUnitTest :app:assembleDebug
adb devices
./gradlew :app:installDebug
cd ..
```

APK: `android_app/app/build/outputs/apk/debug/app-debug.apk`. If the wrapper has not yet been created, follow the Gradle 8.9 setup in `android_app/README.md` (its original Sprint 3 feature summary is outdated).

**Physical Android (current setup):**

```bash
adb reverse tcp:8000 tcp:8000
adb reverse --list
```

Open Janus, check USB / ADB reverse and enter `http://127.0.0.1:8000`. Enter the exact value of `ONE_API_KEY` from `.env` in the masked API key field, then press Connect. Enter the key privately; never share it in screenshots or chat.

**Android emulator:** uncheck USB / ADB reverse and use `http://10.0.2.2:8000`. No ADB reverse is needed for the standard Android emulator connection.

Refresh the device list and select the online agent.

## Supported commands and workspaces

| Input | Expected behavior |
| --- | --- |
| `Open my development workspace` | Render the Development workspace |
| `Show apps` | Render the Application launcher |
| `Show device overview` | Render the Device overview |
| `Janus, can you please launch TextEdit on my Mac?` | Request real TextEdit launch on the Mac agent |
| `Open Notepad` | Simulate Notepad on the Windows simulator |
| `Check device status` | Inspect agent status if permission is granted |
| `Open Chrome and search the internet` | Unsupported; no browser capability or LLM yet |

Select the appropriate online device first. Commands support a limited set of normalized phrases, not unrestricted natural language. The three workspace modes are `overview`, `launch`, and `status`.

### Dynamic interface contract

`GET /devices/{device_id}/interface?mode=overview` returns a versioned JSON specification. Example excerpt for a macOS agent:

```json
{
  "version": 1,
  "device_id": "selected-device-id",
  "title": "Development workspace",
  "components": [
    {"id": "connection", "type": "status", "label": "Connection"},
    {
      "id": "launch_0",
      "type": "button",
      "label": "Open TextEdit",
      "action": {
        "capability": "open_application",
        "parameters": {"application": "textedit"}
      }
    },
    {"id": "activity", "type": "activity", "label": "Latest task"}
  ]
}
```

The complete schema is `shared/schemas/interface.json`. Supported component types: `text`, `button`, `status`, `activity`. Unknown or invalid specs are rejected. Interface generation does not execute tasks or grant permissions. Generated layouts and task history are session-only; saving reusable workspaces and richer controls is future work.

## Capability and permission engine

| Action | Default permission | Scope |
| --- | --- | --- |
| `open_application` | Allowed | Notepad (simulated) or TextEdit (real Mac request) |
| `get_device_status` | Denied | Agent status |
| Arbitrary shell commands | Unsupported | No execution |

Use the CLI to inspect or modify permissions explicitly. The default CLI platform is `windows-simulator`, so specify `--platform macos-test` when controlling your Mac:

```bash
python capability_demo.py --platform macos-test list
python capability_demo.py --platform macos-test revoke get_device_status
python capability_demo.py --platform macos-test grant get_device_status
python capability_demo.py --platform macos-test run get_device_status
```

Refresh Android after changing a permission. Denied buttons should be disabled; the backend independently rejects denied requests. If more than one matching agent is online, pass `--device-id DEVICE_ID` before the subcommand. Permissions are associated with registered device IDs; restarting an agent currently creates a new ID.

## API reference

All operator endpoints except `/health` require `Authorization: Bearer <ONE_API_KEY>`. The device WebSocket uses a device credential, distinct from the operator key.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/health` | Backend health |
| POST | `/devices/register` | Register agent |
| GET | `/devices` | Discover devices and online state |
| GET | `/devices/{device_id}/capabilities` | Supported actions and permissions |
| GET | `/devices/{device_id}/interface?mode=overview` | Generate interface |
| PUT | `/devices/{device_id}/permissions/{action}` | Operator permission management |
| POST | `/tasks` | Submit validated action |
| GET | `/tasks/{task_id}` | Retrieve task result |
| WS | `/ws/device/{device_id}` | Authenticated agent session |

## Testing and Sprint 4 acceptance

From the repository root:

```bash
source .venv/bin/activate
python -m pytest -q
```

Expected baseline for the original Sprint 4 source: eight Python tests. The earlier Sprint 4 delivery reported eight Python tests and fifteen standalone Kotlin checks passing; the full Android build still requires local verification. Backend automated tests use SQLite, not the running PostgreSQL instance.

From `android_app/`:

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

- [ ] Backend tests pass and PostgreSQL starts without data loss.
- [ ] Android APK builds and installs on the physical phone.
- [ ] App authenticates and lists the online agent.
- [ ] Display name, theme and accent persist across app restarts.
- [ ] All three workspace modes render correctly.
- [ ] A generated button launches TextEdit on macOS.
- [ ] Expanded command phrases work; unsupported commands are rejected.
- [ ] Revoked status permission disables the control; granting enables it after refresh.
- [ ] No secrets are tracked by Git.

## Troubleshooting

| Symptom | Action |
| --- | --- |
| Connection refused / curl error 7 | Start Uvicorn in its own Terminal and leave it running. Check `/health`. |
| HTTP 401 | Confirm the app's key matches `ONE_API_KEY`; test with the authenticated curl above. |
| Physical phone cannot connect | Check USB debugging, `adb devices`, `adb reverse --list`, and the USB checkbox. |
| Every device offline | Start an agent in a separate Terminal, refresh, select its current ID. |
| Device missing | Offline devices are hidden by default; enable Show offline devices if needed. |
| Status button disabled / HTTP 403 | Grant the relevant capability to the current device via the CLI. |
| Custom prompt unsupported | Use supported shortcuts; LLM-based planning arrives in Sprint 5. |
| PostgreSQL role `janus` missing | Use existing user `projectone`, not the Docker project name. |
| PostgreSQL connection failed | Check `docker compose ps` and matching host port in compose and `.env`. |
| Interface endpoint missing / HTTP 404 | Ensure Sprint 4 backend patch is applied and restart the backend. |

To inspect database tables without changing data:

```bash
docker compose exec db psql -U projectone -d projectone -c '\dt'
```

To shut down, press Ctrl+C in both agent and backend terminals, then:

```bash
adb reverse --remove tcp:8000  # physical phone only
# Stop database containers; preserve the volume.
docker compose down
```

## Security and current limitations

- Local development only; do not expose the backend to the LAN or public internet. HTTP and the shared operator key are not production authentication or transport security.
- Device identity is ephemeral across agent restarts. Persistent pairing, revocation and per-user authorization are future work.
- The Android app has no permission mutation UI. The existing operator key is privileged; before integrating AI, separate administrative authorization from AI and task-execution privileges.
- Interfaces are structured templates, not LLM-generated arbitrary layouts or code. No shell execution, arbitrary app discovery, or advanced form/slider/chart controls are implemented.
- Android is a controller, not yet a general-purpose execution agent. Windows simulation is not Windows compatibility testing. A real Windows environment is required before release.
- Local preferences are not behavioral profiling or synchronized user context. Task history and generated interfaces are session-only on Android.
- macOS is a test platform; the initial product scope is Android and Windows.

See `docs/security.md` and `docs/sprint-4.md` for further details.

## Roadmap

| Sprint | Milestone | Status |
| --- | --- | --- |
| 1 | Core foundation | Complete |
| 2 | Capability and permission engine | Complete |
| 3 | Native Android controller | Operational on physical Android |
| 4 | Dynamic UI and personalization | Source ready; local acceptance pending |
| 5 | Cloud AI intelligence | Next |
| 6 | Persistent workspaces | Planned |
| 7 | Bidirectional device execution and connectivity | Planned |
| 8 | Contextual intelligence and continuity | Planned |
| 9 | Reliability, security and real-device validation | Planned |
| 10 | MVP release and user validation | Planned |

Sprint 5 will introduce cloud LLM intent understanding, validated action planning and structured interface generation. AI must not be able to grant itself permissions or run arbitrary code.

## Development workflow

Keep credentials and local build outputs out of source control. After local Sprint 4 verification, review the diff and commit intended changes:

```bash
git status --short
git check-ignore .env
git diff --stat
# Stage reviewed source and documentation files only.
git add README.md backend shared android_app tests docs
git diff --cached --stat
git commit -m "Janus 2.0: Sprint 4 dynamic UI and personalization"
```

No open-source license is specified here; do not assume redistribution rights.

---

**J A N U S** · Cross-platform adaptive agentic intelligence · v0.4.0
