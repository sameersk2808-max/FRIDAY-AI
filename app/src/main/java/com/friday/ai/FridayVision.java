package com.friday.ai;
import android.app.*;import android.content.*;import android.os.*;import android.hardware.display.*;import android.media.*;import android.media.projection.*;
public class FridayVision extends Service {
 static volatile boolean active; MediaProjection projection; VirtualDisplay display; ImageReader reader; boolean captured;
 static void report(String message){MainActivity a=MainActivity.current;if(a!=null)a.runOnUiThread(()->{a.visionOn=active;a.reply(message);});}
 public int onStartCommand(Intent intent,int flags,int id){
  try{
   if(intent==null){stopSelf();return START_NOT_STICKY;}
   if(Build.VERSION.SDK_INT>=26){NotificationChannel ch=new NotificationChannel("vision","Screen vision",NotificationManager.IMPORTANCE_LOW);getSystemService(NotificationManager.class).createNotificationChannel(ch);}
   Intent stop=new Intent(this,FridayVision.class).setAction("stop");
   PendingIntent pi=PendingIntent.getService(this,9,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
   Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"vision"):new Notification.Builder(this);
   Notification n=b.setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("FRIDAY screen vision").setContentText("Screen capture active. Tap Stop to end.").addAction(new Notification.Action.Builder(null,"Stop",pi).build()).setOngoing(true).build();
   if("stop".equals(intent.getAction())){active=false;stopSelf();return START_NOT_STICKY;}
   if(Build.VERSION.SDK_INT>=29)startForeground(72,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);else startForeground(72,n);
   if(projection!=null)return START_NOT_STICKY;
   Intent data=intent.getParcelableExtra("data");if(data==null){active=false;report("Screen capture permission data missing.");stopSelf();return START_NOT_STICKY;}
   MediaProjectionManager pm=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
   projection=pm.getMediaProjection(intent.getIntExtra("code",0),data); if(projection==null){active=false;report("Screen capture unavailable.");stopSelf();return START_NOT_STICKY;} active=true; report("Screen vision active.");
   projection.registerCallback(new MediaProjection.Callback(){public void onStop(){stopSelf();}},new Handler(Looper.getMainLooper()));
   android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
   reader=ImageReader.newInstance(dm.widthPixels,dm.heightPixels,android.graphics.PixelFormat.RGBA_8888,2);
   reader.setOnImageAvailableListener(r->{try(Image image=r.acquireLatestImage()){if(image!=null&&!captured){captured=true;int width=image.getWidth(),height=image.getHeight();MainActivity v=MainActivity.current;if(v!=null)v.runOnUiThread(()->v.reply("Screen frame captured locally: "+width+" × "+height));}}catch(Exception ignored){}},new Handler(Looper.getMainLooper()));
   display=projection.createVirtualDisplay("FRIDAY",dm.widthPixels,dm.heightPixels,dm.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,null);
  }catch(Exception e){active=false;report("Screen vision failed: "+e.getClass().getSimpleName());stopSelf();}
  return START_NOT_STICKY;
 }
 public void onDestroy(){boolean was=active;active=false;if(was)report("Screen vision off.");else {MainActivity a=MainActivity.current;if(a!=null)a.runOnUiThread(()->a.visionOn=false);}if(reader!=null)reader.setOnImageAvailableListener(null,null);if(display!=null){display.release();display=null;}if(reader!=null){reader.close();reader=null;}if(projection!=null){MediaProjection p=projection;projection=null;p.stop();}super.onDestroy();}
 public IBinder onBind(Intent i){return null;}
}