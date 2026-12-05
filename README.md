# Project ONE — Sprint 1
Local cloud-brain prototype for Apple Silicon Mac. Python backend, PostgreSQL, authenticated WebSocket, simulated Windows agent and command-line demo. Kotlin Android app will come later.

## Setup (Mac)
After installing Homebrew, Python 3.12 and Docker Desktop, open Docker and run from the project directory:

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
    p.write_text(f'POSTGRES_PASSWORD={password}\nONE_API_KEY={secrets.token_hex(32)}\nDATABASE_URL=postgresql+psycopg://projectone:{password}@127.0.0.1:5432/projectone\n')
    p.chmod(0o600)
PY
docker compose up -d --wait
python -m pytest -q
```

Terminal 1 (backend):
```bash
source .venv/bin/activate
set -a; source .env; set +a
python -m uvicorn backend.app.main:create_app --factory --host 127.0.0.1 --port 8000
```
Terminal 2 (agent):
```bash
source .venv/bin/activate
set -a; source .env; set +a
python -m windows_agent.simulator
```
Terminal 3 (demo):
```bash
source .venv/bin/activate
set -a; source .env; set +a
curl http://127.0.0.1:8000/health
python demo.py
```
All terminals must be in the project directory. API docs: http://127.0.0.1:8000/docs. Operator authorization uses header `Authorization: Bearer <ONE_API_KEY>`.

Stop agent and backend using Ctrl+C in their terminals, then `docker compose down` (keeps the database volume). Do not delete or regenerate .env for an existing database volume. See docs/security.md for limits. SQLite is used for automated tests only; Docker PostgreSQL is used for the local demo.
