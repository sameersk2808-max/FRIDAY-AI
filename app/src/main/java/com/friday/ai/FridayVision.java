package com.friday.ai;
import android.app.*;import android.content.*;import android.os.*;import android.hardware.display.*;import android.media.*;import android.media.projection.*;
public class FridayVision extends Service {
 static volatile boolean active=false,paused=false;static volatile long requestedDurationMs=0;static volatile long framesCaptured=0;
 MediaProjection projection;VirtualDisplay display;ImageReader reader;Handler handler=new Handler(Looper.getMainLooper());Runnable timeout;
 static void report(String message){MainActivity a=MainActivity.current;if(a!=null)a.runOnUiThread(()->{a.visionOn=active;a.reply(message);});}
 public int onStartCommand(Intent intent,int flags,int id){
  try{
   if(intent==null){stopSelf();return START_NOT_STICKY;}
   String action=intent.getAction();
   if("stop".equals(action)){stopSelf();return START_NOT_STICKY;}
   if("pause".equals(action)){if(active&&!paused){paused=true;if(display!=null)display.setSurface(null);report("Screen session paused.");}return START_NOT_STICKY;}
   if("resume".equals(action)){if(active&&paused){paused=false;if(display!=null&&reader!=null)display.setSurface(reader.getSurface());report("Screen session resumed.");}return START_NOT_STICKY;}
   if(Build.VERSION.SDK_INT>=26){NotificationChannel ch=new NotificationChannel("vision","Screen session",NotificationManager.IMPORTANCE_LOW);getSystemService(NotificationManager.class).createNotificationChannel(ch);}
   Intent stop=new Intent(this,FridayVision.class).setAction("stop");PendingIntent pi=PendingIntent.getService(this,9,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
   Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"vision"):new Notification.Builder(this);
   Notification n=b.setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("FRIDAY screen session").setContentText("Local screen capture active. Tap Stop to end.").addAction(new Notification.Action.Builder(null,"Stop",pi).build()).setOngoing(true).build();
   if(Build.VERSION.SDK_INT>=29)startForeground(72,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);else startForeground(72,n);
   if(projection!=null)return START_NOT_STICKY;
   Intent data=intent.getParcelableExtra("data");if(data==null){report("Screen capture permission data missing.");stopSelf();return START_NOT_STICKY;}
   MediaProjectionManager pm=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
   projection=pm.getMediaProjection(intent.getIntExtra("code",Activity.RESULT_OK),data);
   if(projection==null){report("Screen capture unavailable.");stopSelf();return START_NOT_STICKY;}
   active=true;paused=false;framesCaptured=0;report("Continuous local screen session active.");
   projection.registerCallback(new MediaProjection.Callback(){public void onStop(){stopSelf();}},handler);
   android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
   reader=ImageReader.newInstance(dm.widthPixels,dm.heightPixels,android.graphics.PixelFormat.RGBA_8888,3);
   reader.setOnImageAvailableListener(r->{try(Image image=r.acquireLatestImage()){if(image!=null&&!paused){framesCaptured++;}}catch(Exception ignored){}},handler);
   display=projection.createVirtualDisplay("FRIDAY",dm.widthPixels,dm.heightPixels,dm.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
   long duration=intent.getLongExtra("duration_ms",0);
   if(duration>0){timeout=()->{report("FRIDAY screen session time limit reached.");stopSelf();};handler.postDelayed(timeout,duration);}
  }catch(Exception e){report("Screen session failed: "+e.getClass().getSimpleName());stopSelf();}
  return START_NOT_STICKY;
 }
 public void onDestroy(){
  boolean was=active;active=false;paused=false;if(timeout!=null)handler.removeCallbacks(timeout);
  if(was)report("Screen session stopped. Frames captured locally: "+framesCaptured);
  if(reader!=null)reader.setOnImageAvailableListener(null,null);
  if(display!=null){display.release();display=null;}if(reader!=null){reader.close();reader=null;}
  if(projection!=null){MediaProjection p=projection;projection=null;try{p.stop();}catch(Exception ignored){}}
  MainActivity a=MainActivity.current;if(a!=null)a.runOnUiThread(()->{a.visionOn=false;a.setScreenKeepAwake(false);});
  super.onDestroy();
 }
 public IBinder onBind(Intent i){return null;}
}