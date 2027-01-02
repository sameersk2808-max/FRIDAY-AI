export class Room {
  constructor(state) { this.state = state; this.peers = new Set(); }
  async fetch(request) {
    if (request.headers.get("Upgrade") !== "websocket") return new Response("WebSocket required", {status:426});
    const pair = new WebSocketPair();
    const client = pair[0], server = pair[1];
    server.accept();
    if (this.peers.size >= 2) { server.close(1013, "Room full"); return new Response(null,{status:101,webSocket:client}); }
    this.peers.add(server);
    server.addEventListener("message", event => {
      const raw = typeof event.data === "string" ? event.data : "";
      if (!raw || raw.length > 65536) { server.close(1009, "Message too large"); return; }
      let message;
      try { message = JSON.parse(raw); } catch { server.close(1007, "Invalid JSON"); return; }
      if (!message || !["offer","answer","ice","bye","ready"].includes(message.type)) {
        server.close(1008, "Unsupported message"); return;
      }
      for (const peer of this.peers) if (peer !== server && peer.readyState === WebSocket.OPEN) peer.send(raw);
    });
    const remove = () => { this.peers.delete(server); for (const peer of this.peers) if(peer.readyState===WebSocket.OPEN) peer.send(JSON.stringify({type:"bye"})); };
    server.addEventListener("close", remove); server.addEventListener("error", remove);
    return new Response(null, {status:101, webSocket:client});
  }
}
export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method !== "GET" || !url.pathname.startsWith("/signal/"))
      return new Response("FRIDAY signaling endpoint", {headers:{"content-type":"text/plain"}});
    const parts = url.pathname.split("/").filter(Boolean);
    if (parts.length !== 3 || !/^[a-f0-9]{32}$/.test(parts[1]) || !/^[a-f0-9]{64}$/.test(parts[2]))
      return new Response("Invalid room credentials", {status:400});
    const id = env.ROOMS.idFromName(parts[1] + ":" + parts[2]);
    return env.ROOMS.get(id).fetch(request);
  }
};
