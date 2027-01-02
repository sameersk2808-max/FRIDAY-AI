# FRIDAY Remote Screen Relay

This is a one-viewer, consent-gated screen-share prototype.

## What it does

- FRIDAY asks Android for screen-capture permission every time sharing starts.
- The app creates a random private room ID and 256-bit viewer token.
- Video is sent peer-to-peer with WebRTC; the Worker only relays offer/answer/ICE signaling.
- The viewer opens the private link on a second device.
- Either device can end the session. FRIDAY also shows an ongoing Android notification with a Stop action.

The relay does not store screen frames. Anyone who receives the private viewer URL can view that active session, so only share it with a trusted recipient.

## Deploy the signaling Worker

1. Create a Cloudflare Worker project.
2. Deploy `worker.js` as the Worker entry point.
3. Add a Durable Object binding named `ROOMS` pointing to class `Room`.
4. Apply the SQLite Durable Object migration for class `Room` (migration tag `v1`).
5. Deploy and copy the HTTPS Worker address, for example `https://your-worker.workers.dev`.

With Wrangler installed, the included `wrangler.toml` is the configuration. Run `npx wrangler deploy` from this folder. If using the dashboard, configure the binding and migration to match the TOML file before deploying.

## Use

1. Open FRIDAY and choose Start screen sharing.
2. Enter the deployed Worker HTTPS address.
3. Approve Android's screen-capture prompt.
4. Copy the private viewer link FRIDAY displays.
5. Open that link on the second device in a modern browser.
6. Stop sharing from FRIDAY's notification or by saying "stop screen sharing".

## Limitations

- This prototype sends screen video only; it does not send microphone audio or remote input.
- The current ICE configuration uses a public STUN server only. Some mobile/carrier or restrictive networks require a TURN relay, so a connection is not guaranteed on every network.
- Android build, real-device tests, and cross-network tests are still required before calling this production-ready.
- The Cloudflare Worker must be deployed by the repository owner; adding its source to GitHub does not deploy a live relay automatically.
