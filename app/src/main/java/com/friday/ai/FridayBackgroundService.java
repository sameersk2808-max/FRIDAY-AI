package com.friday.ai;

import android.app.*;
import android.content.*;
import android.os.*;

public class FridayBackgroundService extends Service {
 private static final String CHANNEL="friday_background_tasks";
 private static final int ID=6206;
 private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 private boolean stopped=false;
 @Override public void onCreate(){super.onCreate();createChannel();startForeground(ID,build("Preparing queued tasks…"));}
 @Override public int onStartCommand(Intent intent,int flags,int startId){stopped=false;FridayPhase6.recoverInterrupted(this);if(!FridayPhase6.hasPending(this)){stopSelf(startId);return START_NOT_STICKY;}handler.post(()->FridayPhase6.runNext(this,result->{if(!stopped){NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);if(nm!=null)nm.notify(ID,build("Task update: "+shortText(result)));}}));return START_STICKY;}
 private void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);if(nm!=null)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"FRIDAY background tasks",NotificationManager.IMPORTANCE_LOW));}}
 private Notification build(String text){Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);PendingIntent pi=PendingIntent.getActivity(this,6206,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);return b.setSmallIcon(android.R.drawable.ic_popup_sync).setContentTitle("FRIDAY task agent").setContentText(text).setContentIntent(pi).setOngoing(true).build();}
 private static String shortText(String s){if(s==null)return "No result";s=s.replaceAll("\\s+"," ").trim();return s.length()>100?s.substring(0,100):s;}
 static void notifyQueueFinished(Context c){
  if(FridayPhase6.hasPending(c))return;
  if(Build.VERSION.SDK_INT>=26){NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm!=null)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"FRIDAY background tasks",NotificationManager.IMPORTANCE_LOW));}
  NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
  if(nm!=null){Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,CHANNEL):new Notification.Builder(c);nm.notify(ID+1,b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("FRIDAY task queue finished").setContentText("Check task status for completed or failed items.").setAutoCancel(true).build());}
  c.stopService(new Intent(c,FridayBackgroundService.class));
}
 @Override public void onDestroy(){stopped=true;handler.removeCallbacksAndMessages(null);super.onDestroy();}
 @Override public android.os.IBinder onBind(Intent i){return null;}
}
