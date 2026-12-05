# Sprint 6B — Advanced device actions and chat sessions

The chat-first Android app now uses neutral silver/slate surfaces and a fixed graphite dark accent with muted sage status indicators. Chat threads, task snapshots and up to 20 archived conversations per device are kept in private Android preferences (last 100 entries per conversation, latest 300 task snapshots overall). Previous proposals become inert transcript text when stored; ask again for a fresh actionable card. Use Chats > New chat, select a saved conversation, or clear this device's local chats. Clearing local chats does not delete PostgreSQL task records. No cross-device synchronization or encryption beyond the Android app sandbox is provided. Android backup remains disabled. The app still sends up to 12 recent turns, each truncated to 1,000 characters, to Groq when you ask AI.

The agent now stores a registration token with mode 0600 under `~/.janus/devices/`. The first upgraded start registers once; subsequent restarts use the same ID and permissions. Old IDs remain offline; in-memory pre-upgrade conversations cannot be recovered. The backend database stays unchanged. If a database is deliberately reset, stop the agent and remove only its corresponding identity file before re-registering. Do not share these token files. Use one instance per platform/backend on a Mac. This is still local development authentication.

## Advanced capabilities

All new actions default to denied. Grant independently using `python capability_demo.py --platform macos-test grant ACTION`. New action cards show parameters and require the user's tap before submission. The backend validates and dispatches the real arguments; the agent validates again. Existing exact app-launch shortcuts still execute directly when allowed. Groq's JSON reply adds an optional `proposals` array (up to two typed actions); proposals never execute during planning. For multi-step work, ask for one action at a time, review and verify results before continuing. No general computer-use, autonomous execution, file replacement, arbitrary shell or yearly calendar recurrence is included.

| Action | Parameters | Operation |
|---|---|---|
| write_document | text | New unsaved TextEdit document |
| create_calendar_event | title, date (YYYY-MM-DD) | Single all-day event in configured calendar |
| open_vscode | none | Launch VS Code |
| open_project | path | Open existing folder in VS Code |
| create_project_folder | path | Create one folder in workspace |
| write_project_file | path, text | Create a new .py, .kt, .md, .txt, .json or .xml file; no overwrites |
| run_python_project | path | Run a locally approved, SHA-256-matched standalone Python file |

macOS may prompt the launching Terminal or Python process for Automation access to TextEdit or Calendar. Approve only those apps if desired. Calendar must contain one writable calendar named `Janus` (or set `JANUS_CALENDAR_NAME` to another unique writable calendar). Review date and title on the phone before confirming. If an event times out, check Calendar before retrying to avoid duplicates.

Project paths are relative to a locally configured dedicated `JANUS_WORKSPACE_ROOT`; hidden paths, absolute paths, traversal and symlinks are rejected. Parent directories must exist. For testing, use a new dedicated directory, not your actual Janus source tree. VS Code must be installed. Only newly created files are supported, not arbitrary edits to existing code. No Git, Gradle, npm or other project commands yet.

Python run is intentionally more restricted than file creation. After reviewing a specific standalone Python file locally, set `JANUS_RUN_FILE` and `JANUS_RUN_SHA256` in the agent environment, then restart the agent. The hash is checked before execution, Python is invoked in isolated import mode with a reduced environment and a 15-second timeout. This is NOT a sandbox: reviewed code runs with the Mac user's permissions and may read or modify other files, use installed packages or access the network. Do not approve untrusted code. Only one reviewed entrypoint is enabled at a time; changes require re-review. Output is limited. Full projects with local imports, dependencies, build tools or long-running services are not supported by this runner.
