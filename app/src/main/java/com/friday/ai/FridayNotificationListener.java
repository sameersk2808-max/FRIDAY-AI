package com.friday.ai;

import android.app.*;
import android.content.*;
import android.os.*;
import android.service.notification.*;
import android.speech.tts.TextToSpeech;
import android.text.TextUtils;
import android.app.RemoteInput;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class FridayNotificationListener extends NotificationListenerService {
    private static final Map<String, Notification.Action> REPLY_ACTIONS = new ConcurrentHashMap<>();
    private TextToSpeech tts;
    private boolean ready=false;
    @Override public void onCreate(){super.onCreate(); tts=new TextToSpeech(this,s->{ready=s==TextToSpeech.SUCCESS;if(ready)tts.setLanguage(Locale.forLanguageTag("en-IN"));});}
    @Override public void onNotificationPosted(StatusBarNotification sbn){
        if(sbn==null||sbn.getPackageName().equals(getPackageName()))return;
        Notification n=sbn.getNotification(); if(n==null||n.extras==null||((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0))return;
        CharSequence title=n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text=n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if(TextUtils.isEmpty(text))text=n.extras.getCharSequence(Notification.EXTRA_TEXT);
        if(TextUtils.isEmpty(text))return;
        String app=sbn.getPackageName();
        String line=(TextUtils.isEmpty(title)?"":title.toString()+". ")+text.toString();
        if(ready && getSharedPreferences("friday_notifications",MODE_PRIVATE).getBoolean("read_aloud",true)){
            tts.speak(line,TextToSpeech.QUEUE_ADD,null,"notif-"+sbn.getId());
        }
        Notification.Action reply=null;
        if(n.actions!=null)for(Notification.Action a:n.actions){
            if(a!=null&&a.actionIntent!=null&&a.getRemoteInputs()!=null&&a.getRemoteInputs().length>0){reply=a;break;}
        }
        if(reply!=null && getSharedPreferences("friday_notifications",MODE_PRIVATE).getBoolean("suggest_reply",true)){
            String key=app+":"+sbn.getKey();
            REPLY_ACTIONS.put(key,reply);
            Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("notification_reply_key",key).putExtra("notification_reply_title",title==null?"Notification":title.toString())
                .putExtra("notification_reply_text",text.toString());
            PendingIntent pi=PendingIntent.getActivity(this,key.hashCode(),open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            String channel="friday_reply_confirm";
            if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel(channel,"FRIDAY reply confirmations",NotificationManager.IMPORTANCE_DEFAULT));
            Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,channel):new Notification.Builder(this);
            nm.notify(key.hashCode(),b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("FRIDAY: Reply suggestion")
                .setContentText("Review a reply to "+(title==null?"this notification":title)).setContentIntent(pi).setAutoCancel(true).build());
        }
    }
    public static boolean sendConfirmedReply(String key,String message){
        Notification.Action action=REPLY_ACTIONS.remove(key);
        if(action==null||action.actionIntent==null||TextUtils.isEmpty(message))return false;
        try{
            RemoteInput[] inputs=action.getRemoteInputs(); if(inputs==null||inputs.length==0)return false;
            Intent fill=new Intent(); Bundle results=new Bundle();
            results.putCharSequence(inputs[0].getResultKey(),message);
            RemoteInput.addResultsToIntent(inputs,fill,results);
            action.actionIntent.send(null,0,fill); return true;
        }catch(Exception e){return false;}
    }
    @Override public void onDestroy(){if(tts!=null)tts.shutdown();super.onDestroy();}
}