# Janus — Sprint 1

Janus is a cross-platform agentic AI assistant designed to connect devices, execute tasks remotely, and eventually generate adaptive, task-specific interfaces.

Sprint 1 is a local prototype of the planned cloud-brain architecture, developed on an Apple Silicon Mac. It includes a Python backend, PostgreSQL, an authenticated WebSocket, a simulated Windows agent, and a command-line demo. The Kotlin Android app, real Windows execution, cloud AI integration, and dynamic interfaces are planned for later sprints.

## Setup (Mac)

After installing Homebrew, Python 3.12, and Docker Desktop, open Docker Desktop and run the following commands from the Janus project directory.

Ensure the PostgreSQL service in your Docker Compose file maps host port `5433` to container port `5432` (`127.0.0.1:5433:5432`). This avoids a conflict with PostgreSQL already running on the Mac.

```bash
python3.12 -m venv .venv
source .venv/bin/activate
python -m pip install --upgrade pip
python -m pip install -r requirements.txt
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
docker compose up -d --wait
python -m pytest -q
```

The project is named **Janus**, but the PostgreSQL username and database name remain `projectone`, and the API key environment variable remains `ONE_API_KEY` for compatibility with the existing backend. The Docker Compose database password must match `POSTGRES_PASSWORD` in `.env` and the password in `DATABASE_URL`.

## Run Janus

All terminals must be opened in the Janus project directory. Start them in the following order.

### Terminal 1 — Backend

```bash
source .venv/bin/activate
set -a; source .env; set +a
python -m uvicorn backend.app.main:create_app --factory --host 127.0.0.1 --port 8000
```

Wait until Uvicorn reports `Application startup complete`. Keep this terminal running.

### Terminal 2 — Windows agent simulator

```bash
source .venv/bin/activate
set -a; source .env; set +a
python -m windows_agent.simulator
```

Keep this terminal running. The simulator reports simulated task execution; it does not launch real Windows applications on macOS.

### Terminal 3 — Command-line demo

```bash
source .venv/bin/activate
set -a; source .env; set +a
curl http://127.0.0.1:8000/health
python demo.py
```

## API access

- Health endpoint: <http://127.0.0.1:8000/health>
- API documentation: <http://127.0.0.1:8000/docs>
- Operator authorization header: `Authorization: Bearer <ONE_API_KEY>` (replace the placeholder with the actual key from `.env`).

## Stop Janus

Stop the agent and backend using `Ctrl+C` in their respective terminals, then run:

```bash
docker compose down
```

This preserves the PostgreSQL volume. Do not use `docker compose down -v` unless you intentionally want to delete the database volume.

## Configuration and security

- Do not delete or regenerate `.env` for an existing database volume. PostgreSQL credentials are initialized when the volume is first created; editing `.env` alone does not change the stored database password.
- Keep `.env` and any backups containing credentials out of version control.
- SQLite is used for automated tests only; Docker PostgreSQL is used for the local demo.
- See [docs/security.md](docs/security.md) for security limits.

## Future direction

Janus will retain cross-platform, bidirectional agentic assistance as its foundation. Planned extensions include a capability and permission engine, AI-generated functional interfaces, reusable personal workspaces, and cross-device task continuity. Android (Kotlin) and Windows (Python) remain the initial target platforms.
