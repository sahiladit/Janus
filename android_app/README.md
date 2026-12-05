# Janus — Sprint 3 (0.3.0)

Additive Android Studio project. Extract into the existing Janus root as `android_app/`. No Python, PostgreSQL, Docker or .env changes. The old `android/` placeholder can remain.

## Build
- Install Android Studio SDK Platform 35, Build Tools 35.0.0, Platform Tools and Android Emulator. Use an ARM64 API 35 emulator on Apple Silicon.
- Pinned build stack: AGP 8.7.2, Gradle 8.9, Kotlin/Compose compiler 2.1.21, JDK 17, Compose BOM 2024.12.01. Not a latest-version claim. Do not accept automatic upgrades until the first build succeeds.
- Wrapper binaries are not included. From the repository root on macOS, with Android Studio installed:

```sh
export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
export ANDROID_HOME="$HOME/Library/Android/sdk"
mkdir -p "$HOME/.cache/janus-gradle"
curl -fL https://services.gradle.org/distributions/gradle-8.9-bin.zip -o "$HOME/.cache/janus-gradle/gradle-8.9-bin.zip"
curl -fL https://services.gradle.org/distributions/gradle-8.9-bin.zip.sha256 -o "$HOME/.cache/janus-gradle/gradle-8.9-bin.zip.sha256"
(cd "$HOME/.cache/janus-gradle" && printf '%s  gradle-8.9-bin.zip\n' "$(cat gradle-8.9-bin.zip.sha256)" | shasum -a 256 -c - && unzip -qo gradle-8.9-bin.zip)
cd android_app
"$HOME/.cache/janus-gradle/gradle-8.9/bin/gradle" wrapper --gradle-version 8.9 --distribution-type bin
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
If JDK 17 is absent, install `brew install --cask temurin@17` first. Open `android_app/` as the Android Studio project. Select Gradle JDK 17 in settings. Run app on emulator. Alternatively `./gradlew :app:installDebug` when exactly one emulator/device is attached.

## Run locally
Start database (`docker compose up -d --wait`), backend (`source .venv/bin/activate; set -a; source .env; set +a; python -m uvicorn backend.app.main:create_app --factory --host 127.0.0.1 --port 8000`) and simulator (`python -m windows_agent.simulator` in a second shell with same env). Emulator uses http://10.0.2.2:8000. Physical phone via USB debugging: `adb reverse tcp:8000 tcp:8000`, select USB in app; remove mapping after test. Never expose this service to internet or LAN. Enter ONE_API_KEY locally in the masked field; do not send it to anyone. Key is only held in memory. Release build disables connection and cleartext. This is not user authentication or device pairing; shared operator key is development-only.

## Acceptance
1. Wrong key returns HTTP 401. Correct key lists devices. Choose online simulator.
2. Open Notepad button submits a real backend task and polls until completed; result explicitly says simulated.
3. `get_device_status` initially denied unless previously granted. Denied button is disabled. From existing Python environment `python capability_demo.py grant get_device_status`, then refresh in Android; status button enabled. Revoke and refresh; disabled again. Backend also checks every submission.
4. Stop simulator, refresh: offline, buttons disabled. Restart; refresh and select new ID. No automatic retries of task submission. If task still running use Check status, not Send again.
5. Optional: stop simulator, run `python mac_agent.py` (same env), refresh and select macOS device, tap Open textedit. Actual macOS launch needs verification on Mac; not Windows testing.

No LLM, no interface JSON renderer, no native Android executor, persistent pairing, workspace sync, or remote cloud deployment yet. Session task history is in memory only; task status remains in backend. Android polls via HTTP while agent keeps using existing WebSocket. Capability policy remains managed by CLI in this sprint; no permission mutation endpoint used by app. Do not ship this development app with the operator key. Android build/emulator not verified in the authoring environment; unit tests and build must be run on Mac.
