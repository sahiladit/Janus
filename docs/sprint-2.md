# Janus 2.0: Sprint 2

## Contract

`GET /devices/{device_id}/capabilities` returns the server's built-in, platform-specific capability definitions, including a version, parameter JSON Schema, simulation flag and effective permission. This is not runtime probing of installed applications. `PUT /devices/{device_id}/permissions/{action}` with `{"allowed": true}` or `false` changes the local operator's persisted policy. `POST /tasks` retains the existing envelope (`device_id`, `action`, `parameters`). The backend validates the capability and typed parameters, then checks permission and connection before dispatch. Each agent independently checks the supported action and parameters. It never evaluates generated code.

New `get_device_status` is denied by default. The existing allowlisted launch action remains allowed by default for Sprint 1 compatibility; it can be revoked. New capabilities should default to denied. Permissions belong to a registered device ID, not a machine: Sprint 1's agent registers again on restart, so new registrations use defaults. Persistent pairing and separate user, AI, and administrative credentials must be implemented before remote access. The current operator API key can change policy and must not be given to an LLM or an untrusted renderer. Revocation blocks new dispatches, not already-running tasks. No arbitrary shell actions, file management or application discovery are added.

Database: startup creates `device_permissions` without dropping existing tables. For this narrow sprint the existing `tasks.application` field is retained and an empty string stores parameterless actions. General JSON parameter/result storage and formal migrations are a later step before introducing arbitrary new parameter shapes. No changes to Compose, `.env`, database name or port. Keep localhost-only.

## Run

Stop backend and agent; run `python -m pytest -q` in existing venv. Start backend using existing commands (`set -a; source .env; set +a` then `python -m uvicorn backend.app.main:create_app --factory --host 127.0.0.1 --port 8000`). In a separate tab, load the same env then `python -m windows_agent.simulator`. In third tab load env then:

```
python demo.py
python capability_demo.py list
python capability_demo.py run get_device_status
# expected HTTP 403
python capability_demo.py grant get_device_status
python capability_demo.py run get_device_status
python capability_demo.py revoke get_device_status
python capability_demo.py run get_device_status
# expected HTTP 403
```

Optional Mac test: `python mac_agent.py`, then `python demo.py textedit` and `python capability_demo.py --platform macos-test list`. Add `--platform macos-test` before any other capability CLI subcommand to select the Mac agent.

## Dynamic UI integration

A future renderer receives an interface specification containing a button with a capability action, target device ID, validated parameters, and result binding. It renders only supported component types. Clicking invokes the existing task endpoint; it cannot grant permissions. The backend makes the final authorization decision. No renderer or LLM is implemented in this sprint.
