export interface Env {
  FRIDAY_SERVICE_TOKEN: string;
  GITHUB_TOKEN: string;
  LLM_API_KEY: string;
  LLM_BASE_URL: string;
  LLM_MODEL: string;
  REPO_OWNER: string;
  REPO_NAME: string;
  BASE_BRANCH: string;
  PAIRING_STORE: KVNamespace;
  FRIDAY_ADMIN_TOKEN: string;
}

type Patch = { path: string; content: string };

async function sha256(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest)).map(b => b.toString(16).padStart(2, "0")).join("");
}\n\nconst json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json", "cache-control": "no-store" } });

function allowedPath(path: string): boolean {
  return /^app\/src\/main\/java\/com\/friday\/ai\/[A-Za-z0-9_]+\.java$/.test(path)
    || /^app\/src\/test\/java\/com\/friday\/ai\/[A-Za-z0-9_]+Test\.java$/.test(path);
}

async function gh(env: Env, path: string, init: RequestInit = {}) {
  const response = await fetch("https://api.github.com" + path, {
    ...init,
    headers: {
      "authorization": "Bearer " + env.GITHUB_TOKEN,
      "accept": "application/vnd.github+json",
      "x-github-api-version": "2022-11-28",
      "user-agent": "FRIDAY-Self-Development-Service",
      ...(init.body ? { "content-type": "application/json" } : {}),
      ...(init.headers || {})
    }
  });
  const body = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error("GitHub API " + response.status + ": " + JSON.stringify(body).slice(0, 500));
  return body as any;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/health") {
      return json({ service: "FRIDAY development service", status: "ready", mode: "PR-only; human approval required" });
    }
    if (request.method === "POST" && url.pathname === "/v1/admin/pairing-codes") {
      if (!env.FRIDAY_ADMIN_TOKEN || request.headers.get("x-admin-token") !== env.FRIDAY_ADMIN_TOKEN)
        return json({ error: "Unauthorized" }, 401);
      const random = crypto.getRandomValues(new Uint32Array(1))[0] % 90000000;
      const code = String(10000000 + random);
      const digest = await sha256(code);
      await env.PAIRING_STORE.put("pair:" + digest, "unused", { expirationTtl: 600 });
      return json({ pairing_code: code, expires_in_seconds: 600 }, 201);
    }
    if (request.method === "POST" && url.pathname === "/v1/pair") {
      let body: any;
      try { body = await request.json(); } catch { return json({ error: "Expected JSON body" }, 400); }
      const code = typeof body?.pairing_code === "string" ? body.pairing_code.trim() : "";
      const deviceId = typeof body?.device_id === "string" ? body.device_id.trim() : "";
      if (!/^\d{8}$/.test(code) || !/^[A-Za-z0-9-]{8,80}$/.test(deviceId))
        return json({ error: "Invalid pairing request" }, 400);
      const pairKey = "pair:" + await sha256(code);
      if (await env.PAIRING_STORE.get(pairKey) !== "unused") return json({ error: "Pairing code invalid or expired" }, 401);
      await env.PAIRING_STORE.delete(pairKey);
      const tokenBytes = crypto.getRandomValues(new Uint8Array(32));
      const token = Array.from(tokenBytes).map(b => b.toString(16).padStart(2, "0")).join("");
      const tokenHash = await sha256(token);
      await env.PAIRING_STORE.put("device:" + tokenHash, JSON.stringify({ device_id: deviceId, created_at: Date.now() }));
      return json({ device_token: token, device_id: deviceId }, 201);
    }
    if (request.method === "POST" && url.pathname === "/v1/device/unpair") {
      const auth = request.headers.get("authorization") || "";
      const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
      if (!token) return json({ error: "Unauthorized" }, 401);
      const key = "device:" + await sha256(token);
      if (!await env.PAIRING_STORE.get(key)) return json({ error: "Unauthorized" }, 401);
      await env.PAIRING_STORE.delete(key);
      return json({ status: "unpaired" });
    }
    if (request.method !== "POST" || url.pathname !== "/v1/capability-requests") {
      return json({ error: "Not found" }, 404);
    }
    const auth = request.headers.get("authorization") || "";
    const deviceToken = auth.startsWith("Bearer ") ? auth.slice(7) : "";
    if (!deviceToken || !env.PAIRING_STORE || !await env.PAIRING_STORE.get("device:" + await sha256(deviceToken))) {
      return json({ error: "Paired device required" }, 401);
    }
    if (!env.GITHUB_TOKEN || !env.LLM_API_KEY || !env.LLM_BASE_URL || !env.LLM_MODEL) {
      return json({ error: "Service secrets are not configured" }, 503);
    }

    let input: any;
    try { input = await request.json(); } catch { return json({ error: "Expected JSON body" }, 400); }
    const task = typeof input?.task === "string" ? input.task.trim() : "";
    if (!task || task.length > 2000) return json({ error: "task must be 1–2000 characters" }, 400);

    try {
      const llmResponse = await fetch(env.LLM_BASE_URL.replace(/\/$/, "") + "/chat/completions", {
        method: "POST",
        headers: { "authorization": "Bearer " + env.LLM_API_KEY, "content-type": "application/json" },
        body: JSON.stringify({
          model: env.LLM_MODEL,
          temperature: 0.1,
          messages: [
            { role: "system", content: "You are a cautious Android Java maintainer. Propose minimal source changes only. Return a strict JSON object with keys summary (string) and files (array of objects with path and content strings). Only create or update Java files under app/src/main/java/com/friday/ai/ or test files under app/src/test/java/com/friday/ai/. Never edit workflows, Gradle, manifests, permissions, secrets, signing, release, or deployment files. Never add code that bypasses Android security, collects credentials, or performs hidden consequential actions. If the task cannot be safely implemented in these paths, return an empty files array and explain in summary." },
            { role: "user", content: "FRIDAY capability request:\n" + task }
          ]
        })
      });
      const llmBody: any = await llmResponse.json();
      if (!llmResponse.ok) return json({ error: "Code-generation provider failed", status: llmResponse.status }, 502);
      const raw = llmBody?.choices?.[0]?.message?.content;
      if (typeof raw !== "string") return json({ error: "Provider returned no code proposal" }, 502);
      const cleanedRaw = raw.replace(/^```json\s*/i, "").replace(/```\s*$/, "");
      const proposal = JSON.parse(cleanedRaw);
      const patches: Patch[] = proposal.files;
      if (!Array.isArray(patches) || patches.length < 1 || patches.length > 5) {
        return json({ status: "needs_manual_work", summary: proposal.summary || "No safe code patch was generated." }, 200);
      }
      for (const p of patches) {
        if (!p || typeof p.path !== "string" || typeof p.content !== "string" || !allowedPath(p.path) || p.content.length > 40000) {
          return json({ error: "Generated patch rejected by path/size policy" }, 422);
        }
      }

      const owner = env.REPO_OWNER, repo = env.REPO_NAME, base = env.BASE_BRANCH || "joyride-missing-features";
      const baseRef = await gh(env, `/repos/${owner}/${repo}/git/ref/heads/${base}`);
      const baseSha = baseRef.object.sha;
      const baseCommit = await gh(env, `/repos/${owner}/${repo}/git/commits/${baseSha}`);
      const branch = "friday/auto-proposal-" + crypto.randomUUID().slice(0, 8);
      await gh(env, `/repos/${owner}/${repo}/git/refs`, { method: "POST", body: JSON.stringify({ ref: "refs/heads/" + branch, sha: baseSha }) });

      const treeItems = [];
      for (const p of patches) {
        const blob = await gh(env, `/repos/${owner}/${repo}/git/blobs`, {
          method: "POST", body: JSON.stringify({ content: p.content, encoding: "utf-8" })
        });
        treeItems.push({ path: p.path, mode: "100644", type: "blob", sha: blob.sha });
      }
      const tree = await gh(env, `/repos/${owner}/${repo}/git/trees`, {
        method: "POST", body: JSON.stringify({ base_tree: baseCommit.tree.sha, tree: treeItems })
      });
      const commit = await gh(env, `/repos/${owner}/${repo}/git/commits`, {
        method: "POST", body: JSON.stringify({ message: "FRIDAY self-development proposal", tree: tree.sha, parents: [baseSha] })
      });
      await gh(env, `/repos/${owner}/${repo}/git/refs/heads/${branch}`, {
        method: "PATCH", body: JSON.stringify({ sha: commit.sha })
      });
      const pr = await gh(env, `/repos/${owner}/${repo}/pulls`, {
        method: "POST", body: JSON.stringify({
          title: "FRIDAY capability proposal",
          head: branch,
          base,
          body: "## Generated proposal\n\n" + (proposal.summary || "Generated code proposal.") + "\n\n- [ ] Review every changed line\n- [ ] Run CI and inspect logs\n- [ ] Test on a real Android device\n\nThis PR is not auto-merged or auto-released."
        })
      });
      return json({ status: "proposal_created", pull_request: pr.html_url, branch, summary: proposal.summary || "" }, 201);
    } catch (error) {
      return json({ error: "Development request failed", detail: String(error).slice(0, 600) }, 500);
    }
  }
};
