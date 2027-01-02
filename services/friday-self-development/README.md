# FRIDAY Self-Development Service (Cloudflare Worker)

This is a **PR-only proposal service**, not an unrestricted self-modifying agent.

## What it does
- Authenticates FRIDAY using a bearer token.
- Sends a capability request to an OpenAI-compatible code-generation endpoint.
- Accepts at most five Java source/test files, under a strict path allowlist.
- Creates a separate Git branch and a GitHub Pull Request.
- Never merges, changes workflow/Gradle/manifest files, publishes releases, or installs APKs.

## Required encrypted Worker secrets
Set these with `wrangler secret put`:
- `FRIDAY_SERVICE_TOKEN`: long random secret used only by the backend and FRIDAY's secure configuration.
- `GITHUB_TOKEN`: fine-grained GitHub token limited to this repository, with Contents: Read and write, Pull requests: Read and write. Do not use a personal broad-scope token.
- `LLM_API_KEY`: provider key.
- `LLM_BASE_URL`: OpenAI-compatible API base URL.
- `LLM_MODEL`: model identifier supported by that provider.

The three LLM/GitHub credentials belong only in Cloudflare Worker secrets. Do not embed them in Android assets, source, or APK.

## Deploy
1. Create a Cloudflare Worker and deploy this folder with Wrangler.
2. Configure the five encrypted secrets above.
3. Keep the Worker URL private until FRIDAY has authenticated access.
4. Check `GET /health`.
5. Submit a test request to `POST /v1/capability-requests` with JSON `{"task":"..." }` and header `Authorization: Bearer <FRIDAY_SERVICE_TOKEN>`.

## Required safety gates
- Review every generated PR.
- Require GitHub Actions to pass.
- Never auto-merge generated code.
- Build/release and device installation remain separate, user-approved steps.
- Rotate the service token if the APK or logs ever expose it.

## Current limitation
The Worker source is committed, but it is not deployed and no provider/GitHub secrets are configured by this repository change. FRIDAY's Android app is not yet wired to call this endpoint. A deployed URL and authenticated app integration are required before end-to-end use.
