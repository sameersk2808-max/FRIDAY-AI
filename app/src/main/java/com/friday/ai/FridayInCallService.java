package com.friday.ai;

import android.telecom.*;
import android.os.Build;

public class FridayInCallService extends InCallService {
    private static volatile Call activeCall;
    @Override public void onCallAdded(Call call){super.onCallAdded(call);activeCall=call;}
    @Override public void onCallRemoved(Call call){if(activeCall==call)activeCall=null;super.onCallRemoved(call);}
    public static boolean answerCurrentCall(){
        Call c=activeCall;
        if(c==null||c.getState()!=Call.STATE_RINGING)return false;
        try{c.answer(VideoProfile.STATE_AUDIO_ONLY);return true;}catch(Exception e){return false;}
    }
}