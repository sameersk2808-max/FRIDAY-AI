export class Room {
  constructor(state) { this.state = state; this.peers = new Set(); this.offer = null; this.ice = []; }
  async fetch(request) {
    if (request.headers.get("Upgrade") !== "websocket") return new Response("WebSocket required", {status:426});
    const pair = new WebSocketPair();
    const client = pair[0], server = pair[1];
    server.accept();
    if (this.peers.size >= 2) { server.close(1013, "Room full"); return new Response(null,{status:101,webSocket:client}); }
    this.peers.add(server);
    if (this.offer) { server.send(this.offer); for (const candidate of this.ice) server.send(candidate); }
    server.addEventListener("message", event => {
      const raw = typeof event.data === "string" ? event.data : "";
      if (!raw || raw.length > 65536) { server.close(1009, "Message too large"); return; }
      let message;
      try { message = JSON.parse(raw); } catch { server.close(1007, "Invalid JSON"); return; }
      if (!message || !["offer","answer","ice","bye","ready"].includes(message.type)) {
        server.close(1008, "Unsupported message"); return;
      }
      if (message.type === "offer") this.offer = raw;
      if (message.type === "ice") { this.ice.push(raw); if (this.ice.length > 64) this.ice.shift(); }
      for (const peer of this.peers) if (peer !== server && peer.readyState === WebSocket.OPEN) peer.send(raw);
    });
    const remove = () => { this.peers.delete(server); if (this.peers.size === 0) { this.offer = null; this.ice = []; } for (const peer of this.peers) if(peer.readyState===WebSocket.OPEN) peer.send(JSON.stringify({type:"bye"})); };
    server.addEventListener("close", remove); server.addEventListener("error", remove);
    return new Response(null, {status:101, webSocket:client});
  }
}
const RECEIVER = `<!doctype html><html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>FRIDAY Remote Screen</title><style>body{font:16px system-ui;background:#101522;color:#edf4ff;margin:0;padding:24px;max-width:760px;margin:auto}video{width:100%;background:#05080d;border-radius:12px;margin-top:16px}#status{color:#9ecfff}</style><h2>FRIDAY Remote Screen</h2><p id="status">Waiting for FRIDAY…</p><video id="screen" autoplay playsinline controls></video><script>
const q=new URLSearchParams(location.search),room=q.get("room"),token=q.get("token"),status=document.getElementById("status"),video=document.getElementById("screen");
if(!/^[a-f0-9]{32}$/.test(room||"")||!/^[a-f0-9]{64}$/.test(token||"")){status.textContent="Invalid or missing private share link.";}
else{
 const ws=new WebSocket("wss://"+location.host+"/signal/"+room+"/"+token),pc=new RTCPeerConnection({iceServers:[{urls:"stun:stun.l.google.com:19302"}]});let pendingIce=[];
 pc.ontrack=e=>{video.srcObject=e.streams[0];status.textContent="Live screen connected";};
 pc.onicecandidate=e=>{if(e.candidate&&ws.readyState===1)ws.send(JSON.stringify({type:"ice",candidate:e.candidate}));};
 pc.onconnectionstatechange=()=>{status.textContent="WebRTC: "+pc.connectionState;};
 ws.onopen=()=>status.textContent="Secure relay connected; waiting for phone…";
 ws.onmessage=async e=>{const m=JSON.parse(e.data);if(m.type==="offer"){await pc.setRemoteDescription(m.sdp);for(const ice of pendingIce)try{await pc.addIceCandidate(ice);}catch(_){}pendingIce=[];const a=await pc.createAnswer();await pc.setLocalDescription(a);ws.send(JSON.stringify({type:"answer",sdp:pc.localDescription}));}if(m.type==="ice"&&m.candidate){if(pc.remoteDescription)try{await pc.addIceCandidate(m.candidate);}catch(_){}else pendingIce.push(m.candidate);}if(m.type==="bye")status.textContent="FRIDAY ended sharing.";};
 ws.onerror=()=>status.textContent="Relay connection failed";ws.onclose=()=>status.textContent="Relay disconnected";
}
</script></html>`;
export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/")
      return new Response(RECEIVER, {headers:{"content-type":"text/html; charset=utf-8","cache-control":"no-store"}});
    if (request.method !== "GET" || !url.pathname.startsWith("/signal/"))
      return new Response("FRIDAY signaling endpoint", {headers:{"content-type":"text/plain"}});
    const parts = url.pathname.split("/").filter(Boolean);
    if (parts.length !== 3 || !/^[a-f0-9]{32}$/.test(parts[1]) || !/^[a-f0-9]{64}$/.test(parts[2]))
      return new Response("Invalid room credentials", {status:400});
    const id = env.ROOMS.idFromName(parts[1] + ":" + parts[2]);
    return env.ROOMS.get(id).fetch(request);
  }
};
