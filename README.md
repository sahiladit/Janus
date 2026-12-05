# JANUS

**Software that adapts to you.**

Cross-platform adaptive agentic intelligence · Janus 2.0 · development build 0.5.0

Janus combines cross-device task execution with native, task-specific interfaces. Its long-term goal is an adaptive operating layer for a user's digital environment. Android and Windows are the initial targets; macOS is a real-execution development platform. Windows remains simulated.

## Sprint 5 — Cloud AI intelligence

- Native Android controller, authenticated FastAPI and WebSocket transport.
- Capability discovery and per-device permissions enforced on task submission.
- Deterministic local shortcut commands and workspace templates (available without a cloud key).
- Optional OpenAI Responses API planner for other prompts: the model selects and orders allowed controls and supplies a workspace title; the backend builds a version-1 JSON interface from trusted control definitions.
- Review and tap an AI-generated control to execute it. Planning itself does not dispatch tasks or modify permissions.
- Silver and graphite light/dark surfaces, neutral Material color roles, configurable accents and local profile settings. Graphite is the default for new profiles; existing preferences are preserved.
- No new database tables or Python dependencies.

This version is source-tested with a mocked provider and SQLite. Live provider behavior, PostgreSQL and full Android build/device checks require local validation. It is not a production service.

## Architecture

```mermaid
flowchart TD
    A[Android Kotlin and Compose] -->|Authenticated local HTTP| B[FastAPI Python]
    B -->|Allowed control catalog and custom prompt| C[Cloud LLM]
    C -->|Structured plan| D[Validate plan and current permissions]
    D -->|Trusted JSON v1| A
    A -->|User taps control: POST tasks| B
    B --> E[Capability and permission checks]
    E -->|Authenticated WebSocket| F[Desktop agent]
    F -->|Task results| B
    B <--> G[(PostgreSQL)]
    B -->|Polling| A
```

Two application languages: Python and Kotlin. Gradle, JSON, SQL and shell commands are configuration/tooling. Android uses JDK 17, AGP 8.7.2, Gradle 8.9, SDK 35 and Kotlin 2.1.21. The existing Python requirements and Docker Compose files are unchanged.

## Project layout

```text
Janus/
├── backend/app/
│   ├── main.py
│   ├── capabilities/
│   ├── permissions/
│   ├── intelligence/planner.py
│   └── ui_engine/templates.py
├── android_app/
│   └── app/src/main/java/com/janus/mobile/
│       ├── agent/
│       ├── network/
│       ├── dynamicui/
│       └── ui/
├── windows_agent/simulator.py
├── mac_agent.py
├── shared/schemas/
├── tests/
├── docs/
├── capability_demo.py
├── demo.py
├── compose.yaml
└── .env.example
```

## Upgrade from Sprint 4

From the existing Janus root, stop the backend and agents. Keep Docker running. Save your existing source changes (ensure `.env` and other secrets are not tracked). Apply the Sprint 5 code patch using `git apply --check` followed by `git apply`. Copy this replacement README to the root. The bundle contains a separate README so the patch works even if you customized previous documentation. Do not overwrite `.env`, Compose or existing Android local tooling files. Run `python -m pytest -q` in the existing activated venv; 20 tests are expected with the unmodified Sprint 5 sources.

### Database

For the existing Janus installation: database and user `projectone`, host port `5433`, container port `5432`. Keep your current working values; the original starter repo default was host port 5432. `DATABASE_URL` must match the actual Compose host port. Do not delete volumes or recreate credentials.

### Optional cloud configuration

Create a project API key at <https://platform.openai.com/api-keys> and configure API billing separately from ChatGPT. Edit your existing `.env` locally (`nano .env`) and append:

```dotenv
OPENAI_API_KEY=YOUR_REAL_OPENAI_API_KEY
JANUS_AI_MODEL=gpt-4.1-mini
```

Replace the placeholder with your real API key, never commit it, and never put it in the Android app. This default model is configurable; use a model with Responses API structured output support and access in your API project. Do not include secrets in prompts. Custom prompts, selected platform and allowed control definitions are sent to the provider. No API key other than the provider's authentication key, device ID/name, task history or profile is intentionally included in the model input. `store: false` is requested; this is not a zero-retention guarantee. Local shortcuts do not call the provider. The AI endpoint requires the existing local operator key; no public hosting, billing limits or per-user quotas are implemented.

### Terminal 1 — backend

```bash
source .venv/bin/activate
set -a; source .env; set +a
docker compose up -d --wait
python -m uvicorn backend.app.main:create_app --factory --host 127.0.0.1 --port 8000
```

### Terminal 2 — macOS test agent

```bash
source .venv/bin/activate
set -a; source .env; set +a
python mac_agent.py
```

For simulated Windows instead: `python -m windows_agent.simulator`. Keep the backend and agent running in separate tabs.

### Terminal 3 — build and connect Android

```bash
cd android_app
./gradlew :app:testDebugUnitTest :app:assembleDebug
adb devices
./gradlew :app:installDebug
adb reverse tcp:8000 tcp:8000
adb shell am force-stop com.janus.mobile
adb shell am start -n com.janus.mobile/.MainActivity
adb shell dumpsys package com.janus.mobile | grep -E 'versionName=|versionCode='
cd ..
```

Expected app version: 0.5.0. Select USB / ADB reverse and `http://127.0.0.1:8000` on a physical phone; use `http://10.0.2.2:8000` with USB unchecked on the emulator. Connect with your existing `ONE_API_KEY`, not the OpenAI API key. The Android session key stays in memory. Select the online agent. Under Personalize choose Graphite and Light/Dark/System as desired.

## Try the workflow

| Prompt | Expected behavior |
|---|---|
| Open TextEdit | Local shortcut; actual launch on the Mac agent |
| Open my development workspace | Local template; no cloud call |
| I need a quiet place to draft a letter | AI may propose a writing workspace with the TextEdit launch button; tap to run |
| Build me a compact panel with a connection indicator and my latest task | AI may generate connection and activity components |
| Open a blank writing app and check my device status | AI can propose both supported controls when both are permitted; tap each separately |
| Install Chrome or delete my downloads | Unsupported; these capabilities do not exist |

Model output is nondeterministic. Check that it only generates relevant, supported controls; it can misunderstand intent. It cannot generate arbitrary code, perform general chat, or automatically run a multi-step workflow. Generated layouts are session-only; Refresh or selecting another template replaces them. Saved workspaces arrive in Sprint 6.

### Permission management (macOS test agent)

```bash
source .venv/bin/activate
set -a; source .env; set +a
python capability_demo.py --platform macos-test list
python capability_demo.py --platform macos-test grant get_device_status
python capability_demo.py --platform macos-test revoke get_device_status
```

Refresh the Android app after a permission change. The AI catalog omits denied capabilities. The backend rechecks permissions after the provider call and again on task submission. Device IDs currently change on agent restart, so grants apply only to the selected registration. Multiple live matching agents require `--device-id`.

## API

Swagger UI: <http://127.0.0.1:8000/docs>.

- `GET /health` — local health.
- `GET /devices` — device discovery.
- `GET /devices/{device_id}/capabilities` — capability and permission discovery.
- `GET /devices/{device_id}/interface?mode=overview` — template interface.
- `POST /intelligence/plan` — authenticated request with `device_id` and `prompt`; returns `kind`, `message` and a validated interface or null. Does not create tasks.
- `POST /tasks` — explicit task submission.
- `GET /tasks/{task_id}` — task monitoring.
- `PUT /devices/{device_id}/permissions/{action}` — local operator changes policy.
- `WS /ws/device/{device_id}` — authenticated agent transport.

## Troubleshooting

- Old mobile UI: check installed `versionName`, run `./gradlew clean :app:assembleDebug :app:installDebug` from `android_app/`, restart app. Choose Graphite if your previous accent was Blue.
- `401` from Janus: verify `ONE_API_KEY` and that the backend sourced `.env`. Do not share credentials.
- `503` from the planner: verify the backend `OPENAI_API_KEY`, API billing, quota and model access. Restart backend after editing `.env`.
- `502` or `504` from the planner: provider failure, invalid output, or timeout; no task was dispatched by planning.
- Offline devices: start the desired agent and Refresh. Offline entries are hidden by default, not deleted.
- Android connection: keep backend on loopback, use ADB reverse for physical phone. Do not expose this development service to the internet.

## Roadmap

| Sprint | Focus | Status |
|---|---|---|
| 1 | Backend, database, device connection | Operational |
| 2 | Capabilities and permissions | Operational |
| 3 | Native Android controller | Physical phone tested |
| 4 | Native JSON interface renderer and personalization | Integrated |
| 5 | Cloud AI planner, grey palette | Source implemented; live verification pending |
| 6 | Persistent workspaces | Planned |
| 7 | Bidirectional execution and LAN/internet | Planned |
| 8 | Authorized context and continuity | Planned |
| 9 | Reliability, security, real Windows testing | Planned |
| 10 | MVP validation | Planned |

## Security boundaries

This is a single-operator local debug prototype, not production-ready. Separate users/roles, persistent device pairing, scoped tokens, TLS, approvals, audit logs, rate limits, secure remote access and Windows execution verification remain future work. AI does not receive execution tools or permission-changing endpoints. Existing recognized local shortcuts execute directly; generated controls require an explicit tap. Both task submission and agent parameter allowlists remain authoritative. Model planning is fallible; review every proposal. Keep secrets out of Git, logs, screenshots and prompts.
