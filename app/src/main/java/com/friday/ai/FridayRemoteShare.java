package com.friday.ai;

import android.app.*;
import android.content.*;
import android.media.projection.MediaProjection;
import android.os.*;
import org.json.JSONObject;
import org.webrtc.*;
import okhttp3.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Consent-gated, one-viewer WebRTC screen sender. Stops when either peer disconnects. */
public final class FridayRemoteShare extends Service {
    static final String ACTION_STOP = "com.friday.ai.REMOTE_SHARE_STOP";
    static volatile boolean active;
    private OkHttpClient http;
    private WebSocket socket;
    private PeerConnectionFactory factory;
    private PeerConnection peer;
    private EglBase egl;
    private ScreenCapturerAndroid capturer;
    private SurfaceTextureHelper texture;
    private VideoSource videoSource;
    private VideoTrack videoTrack;
    private boolean disposed;
    private boolean remoteDescriptionSet;
    private final List<IceCandidate> pendingRemoteIce = new ArrayList<>();

    @Override public int onStartCommand(Intent i,int flags,int id) {
        if (i == null || ACTION_STOP.equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (active) return START_NOT_STICKY;
        Intent grant = i.getParcelableExtra("data");
        String wsUrl = i.getStringExtra("wsUrl");
        if (grant == null || wsUrl == null || !wsUrl.startsWith("wss://")) { stopSelf(); return START_NOT_STICKY; }
        startForeground(73, notification());
        try { begin(grant, wsUrl); }
        catch (Exception e) { report("Remote share could not start: " + e.getClass().getSimpleName()); stopSelf(); }
        return START_NOT_STICKY;
    }

    private Notification notification() {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager.class)
            .createNotificationChannel(new NotificationChannel("remote_share","FRIDAY remote screen",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop=PendingIntent.getService(this,73,new Intent(this,FridayRemoteShare.class).setAction(ACTION_STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"remote_share"):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("FRIDAY remote screen sharing")
            .setContentText("Screen is being shared with one paired viewer. Tap Stop to end.")
            .setOngoing(true).addAction(new Notification.Action.Builder(null,"Stop sharing",stop).build()).build();
    }

    private void begin(Intent grant,String wsUrl) {
        active=true; disposed=false;
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(this).createInitializationOptions());
        egl=EglBase.create();
        factory=PeerConnectionFactory.builder()
            .setVideoEncoderFactory(new DefaultVideoEncoderFactory(egl.getEglBaseContext(),true,true))
            .setVideoDecoderFactory(new DefaultVideoDecoderFactory(egl.getEglBaseContext())).createPeerConnectionFactory();
        PeerConnection.RTCConfiguration config=new PeerConnection.RTCConfiguration(
            Collections.singletonList(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()));
        config.sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN;
        peer=factory.createPeerConnection(config,new PeerConnection.Observer(){
            public void onSignalingChange(PeerConnection.SignalingState s){}
            public void onIceConnectionChange(PeerConnection.IceConnectionState s){if(s==PeerConnection.IceConnectionState.FAILED||s==PeerConnection.IceConnectionState.CLOSED)stopSelf();}
            public void onIceConnectionReceivingChange(boolean b){}
            public void onIceGatheringChange(PeerConnection.IceGatheringState s){}
            public void onIceCandidate(IceCandidate c){JSONObject v=new JSONObject();try{v.put("sdpMid",c.sdpMid);v.put("sdpMLineIndex",c.sdpMLineIndex);v.put("candidate",c.sdp);}catch(Exception ignored){}send(json("ice","candidate",v));}
            public void onIceCandidatesRemoved(IceCandidate[] c){}
            public void onAddStream(MediaStream s){}
            public void onRemoveStream(MediaStream s){}
            public void onDataChannel(DataChannel c){}
            public void onRenegotiationNeeded(){}
            public void onAddTrack(RtpReceiver r,MediaStream[] s){}
            public void onConnectionChange(PeerConnection.PeerConnectionState s){if(s==PeerConnection.PeerConnectionState.FAILED||s==PeerConnection.PeerConnectionState.CLOSED)stopSelf();}
        });
        if(peer==null)throw new IllegalStateException("PeerConnection unavailable");
        videoSource=factory.createVideoSource(true);
        capturer=new ScreenCapturerAndroid(grant,new MediaProjection.Callback(){@Override public void onStop(){stopSelf();}});
        texture=SurfaceTextureHelper.create("FRIDAY-ScreenCapture",egl.getEglBaseContext());
        capturer.initialize(texture,getApplicationContext(),videoSource.getCapturerObserver());
        capturer.startCapture(1280,720,15);
        videoTrack=factory.createVideoTrack("friday-screen",videoSource);
        peer.addTrack(videoTrack,Collections.singletonList("friday-screen"));

        http=new OkHttpClient.Builder().pingInterval(20,TimeUnit.SECONDS).build();
        Request request=new Request.Builder().url(wsUrl).build();
        socket=http.newWebSocket(request,new WebSocketListener(){
            @Override public void onOpen(WebSocket ws,Response response){report("Remote relay connected; creating secure video session.");createOffer();}
            @Override public void onMessage(WebSocket ws,String text){handle(text);}
            @Override public void onFailure(WebSocket ws,Throwable t,Response response){report("Remote relay disconnected.");stopSelf();}
            @Override public void onClosed(WebSocket ws,int code,String reason){stopSelf();}
        });
    }

    private void createOffer(){
        peer.createOffer(new SdpObserver(){
            public void onCreateSuccess(SessionDescription s){peer.setLocalDescription(new SdpObserver(){
                public void onSetSuccess(){JSONObject body=new JSONObject();try{body.put("type",s.type.canonicalForm());body.put("sdp",s.description);}catch(Exception ignored){}send(json("offer","sdp",body));}
                public void onSetFailure(String e){report("Could not set local WebRTC description.");stopSelf();}
                public void onCreateSuccess(SessionDescription x){} public void onCreateFailure(String e){}
            },s);}
            public void onSetSuccess(){} public void onCreateFailure(String e){report("Could not create WebRTC offer.");stopSelf();}
            public void onSetFailure(String e){}
        },new MediaConstraints());
    }

    private void handle(String raw){
        try{
            JSONObject m=new JSONObject(raw);String type=m.optString("type");
            if("answer".equals(type)){
                JSONObject s=m.getJSONObject("sdp");
                peer.setRemoteDescription(new SdpObserver(){public void onSetSuccess(){remoteDescriptionSet=true;for(IceCandidate candidate:pendingRemoteIce)peer.addIceCandidate(candidate);pendingRemoteIce.clear();report("Live screen connected to remote viewer.");}
                    public void onSetFailure(String e){stopSelf();} public void onCreateSuccess(SessionDescription d){} public void onCreateFailure(String e){}},
                    new SessionDescription(SessionDescription.Type.fromCanonicalForm(s.getString("type")),s.getString("sdp")));
            }else if("ice".equals(type)){
                JSONObject c=m.getJSONObject("candidate");
                IceCandidate candidate=new IceCandidate(c.optString("sdpMid"),c.optInt("sdpMLineIndex"),c.getString("candidate"));if(remoteDescriptionSet)peer.addIceCandidate(candidate);else pendingRemoteIce.add(candidate);
            }else if("bye".equals(type)){report("Remote viewer disconnected; sharing stopped.");stopSelf();}
        }catch(Exception e){report("Invalid remote signaling message.");stopSelf();}
    }

    private JSONObject json(String type,String key,JSONObject value){
        try{return new JSONObject().put("type",type).put(key,value);}catch(Exception e){return new JSONObject();}
    }
    private void send(JSONObject m){WebSocket s=socket;if(s!=null&&m!=null)s.send(m.toString());}
    private void report(String s){MainActivity a=MainActivity.current;if(a!=null)a.runOnUiThread(()->a.reply(s));}

    @Override public void onDestroy(){
        active=false;remoteDescriptionSet=false;pendingRemoteIce.clear();
        if(!disposed){disposed=true;send(new JSONObjectSafe().bye());}
        if(socket!=null){socket.close(1000,"FRIDAY share stopped");socket=null;}
        if(capturer!=null){try{capturer.stopCapture();}catch(Exception ignored){}capturer.dispose();capturer=null;}
        if(videoTrack!=null){videoTrack.dispose();videoTrack=null;}
        if(videoSource!=null){videoSource.dispose();videoSource=null;}
        if(peer!=null){peer.close();peer.dispose();peer=null;}
        if(texture!=null){texture.dispose();texture=null;}
        if(factory!=null){factory.dispose();factory=null;}
        if(egl!=null){egl.release();egl=null;}
        if(http!=null){http.dispatcher().executorService().shutdown();http.connectionPool().evictAll();http=null;}
        MainActivity a=MainActivity.current;if(a!=null)a.runOnUiThread(()->a.visionOn=false);
        super.onDestroy();
    }
    private static final class JSONObjectSafe { JSONObject bye(){try{return new JSONObject().put("type","bye");}catch(Exception e){return new JSONObject();}} }
    @Override public android.os.IBinder onBind(Intent i){return null;}
}
