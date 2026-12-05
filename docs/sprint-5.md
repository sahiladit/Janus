# Sprint 5 — AI planner

See the root README for setup and acceptance tests. The new `POST /intelligence/plan` route requires operator authentication, a live selected device and a nonblank prompt. The backend supplies a catalog of allowed controls and asks a configurable OpenAI or Groq model to choose an ordered unique subset using Structured Outputs. Pydantic and the trusted server catalog constrain and revalidate the result before compiling it into the existing v1 interface. No execution tools or permission changes are exposed to the model. The Kotlin client decodes the same v1 contract, then uses existing task execution and polling after the user taps a button. Local shortcuts and templates remain available with no provider key.

Tests use an injected planner and mocked HTTP transport, not paid live calls. Python tests run with SQLite. Android compilation and live provider behavior must be verified locally.

## Groq provider

Set `JANUS_AI_PROVIDER=groq`, `GROQ_API_KEY` to your private Groq key, and `JANUS_AI_MODEL=openai/gpt-oss-120b` in the root `.env`. The backend sends a strict JSON Schema request to Groq Chat Completions; the existing Pydantic and catalog checks still apply. OpenAI remains the default provider when `JANUS_AI_PROVIDER` is unset. Restart the backend after changing configuration. Do not put the provider key in the Android app or commit `.env`.
