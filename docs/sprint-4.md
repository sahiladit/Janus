# Janus Sprint 4 — Dynamic UI

Upgrade both backend and Android together. The existing database and environment are unchanged.

- `GET /devices/{device_id}/interface?mode=overview|launch|status` is authenticated with the existing local operator key. It returns a deterministic JSON layout, not AI-generated code. Generation has no execution side effects.
- Android parses v1 specs strictly; unknown versions, components, actions, extra parameters and incorrect target IDs fail closed. It binds actions to the selected device's discovered capabilities and rechecks permissions before submission. The backend and agent continue their own checks.
- Profile settings (name, appearance, accent, offline visibility and USB choice) are stored locally. The API key remains memory-only. No new account, AI provider, database table or Python dependency.
- Workspace templates: Development workspace, Application launcher, Device overview. Actual app launches are limited to TextEdit on the macOS test agent and simulated Notepad on the Windows simulator. Status is permission-gated. No invented Git, terminal or backend restart actions.
- Run `python -m pytest -q` in the repository root. From `android_app`, run `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:installDebug`. Android unit tests add a JVM JSON implementation for testing only. Use USB ADB reverse on a physical phone.
- Try `Janus, can you please launch TextEdit on my Mac?`, `open my development workspace`, `show apps`, `show device overview` and an unsupported request. Select the appropriate device first. The router matches supported phrases only.
- Verify status buttons remain disabled when denied; grant/revoke via the existing CLI and refresh. The backend still rejects unauthorized task submission. Profile changes survive app restarts; generated layouts and task history are session-only. Saved reusable workspaces are Sprint 6.
- Local prototype only. Shared operator key, HTTP development transport, ephemeral device IDs, no LLM, no Windows runtime testing. Native APK must be built and tested on the user's Android device.
