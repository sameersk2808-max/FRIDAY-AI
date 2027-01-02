# FRIDAY release, updater, and Worker setup

This branch contains the updater and deployment configuration. Live update and pairing remain disabled until the owner configures the credentials below. Never paste secrets into chat, source files, or issue comments.

## 1. Create a permanent Android release signing key

Use one keystore for every future FRIDAY release. If the key is lost or changed, Android will reject updates over the installed app.

Create a JKS keystore with `keytool -genkeypair` (RSA 2048 or stronger, validity 10,000 days). Keep the keystore and passwords private and make an offline backup. Do not use a temporary CI debug key.

Add these GitHub Actions repository secrets under Settings → Secrets and variables → Actions:
- `FRIDAY_KEYSTORE_B64`: base64 encoding of the complete JKS file (single line).
- `FRIDAY_KEYSTORE_PASSWORD`
- `FRIDAY_KEY_ALIAS`
- `FRIDAY_KEY_PASSWORD`

The workflow exports the certificate fingerprint, signs the release APK, generates `update-manifest.json` with the APK SHA-256, and publishes the signed APK as the latest GitHub release. CI falls back to a debug APK while signing secrets are absent; that debug APK is for testing only and is not eligible for verified self-update.

## 2. Deploy the Cloudflare Worker

From the `services/friday-self-development` directory, install Wrangler and authenticate to the Cloudflare account:

```sh
npx wrangler login
npx wrangler kv namespace create FRIDAY_PAIRING_STORE
```

Copy the namespace ID returned by Cloudflare into `wrangler.toml`, replacing `REPLACE_WITH_CLOUDFLARE_KV_NAMESPACE_ID`. Do not commit credentials.

Set Worker secrets (Wrangler prompts for each value):
```sh
npx wrangler secret put FRIDAY_ADMIN_TOKEN
npx wrangler secret put GITHUB_TOKEN
npx wrangler secret put LLM_API_KEY
npx wrangler secret put LLM_BASE_URL
npx wrangler secret put LLM_MODEL
npx wrangler secret put FRIDAY_SERVICE_TOKEN
```

Use a GitHub token restricted to this repository with the minimum permissions needed to create branches and pull requests. The LLM base URL must be the provider's API base, and the model must be available to that key.

Deploy and check health:
```sh
npx wrangler deploy
curl https://YOUR-WORKER.workers.dev/health
```

The admin token is only for creating pairing codes. Keep it off the Android app. Create a one-time code by POSTing to `/v1/admin/pairing-codes` with header `x-admin-token: YOUR_ADMIN_TOKEN`; enter the returned 8-digit code and Worker URL in FRIDAY Settings within 10 minutes.

## 3. Android update behavior

FRIDAY checks the latest public GitHub release manifest over HTTPS, verifies its SHA-256, verifies the APK package name and pinned signing-certificate SHA-256, then opens Android's PackageInstaller session. Android still displays its own install confirmation. If Android asks for permission to install unknown apps, enable it for FRIDAY in system settings and run Check for updates again.

The updater refuses updates until a fixed signing key has been configured and the release contains a matching manifest. Do not replace the signing key after the first signed release.

## 4. Real-device test checklist

On the Realme Android phone:
1. Install the first signed release APK from GitHub Releases.
2. Open FRIDAY → Settings → Updates & Security → Check now.
3. Confirm a no-update response when already current.
4. Publish a higher-version signed test release and verify checksum/signature checks pass.
5. Confirm Android shows its install confirmation; cancel once, then repeat and accept.
6. Verify FRIDAY opens and reports the new version after installation.
7. Pair using a fresh one-time code; confirm capability requests work only while paired.
8. Clear pairing and confirm protected requests are rejected.
9. Test app-launch retry with a safe app-open command. Do not test retry against calls, messages, purchases, or publishing.

A CI build is not a substitute for this real-device test. Record Android version, FRIDAY version, and observed result for each item.
