package com.friday.ai;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.Color;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;

/** Local, non-interactive annotations and target markers over the active app. */
final class FridayScreenOverlay {
    private static View layer;
    private static WindowManager manager;
    private static final List<Item> items = new ArrayList<>();
    private static final List<Mark> marks = new ArrayList<>();
    private static float cursorX=-1,cursorY=-1;
    private static boolean cursorVisible;

    private static final class Item { final Rect bounds; final String label; Item(Rect b,String s){bounds=b;label=s;} }
    private static final class Mark { final int kind; final Rect a,b; Mark(int k,Rect x,Rect y){kind=k;a=x;b=y;} }

    static void showAnnotations(AccessibilityService service) {
        AccessibilityNodeInfo root=service.getRootInActiveWindow(); if(root==null)return;
        synchronized(items){items.clear();collect(root,0);}
        ensureLayer(service); if(layer!=null)layer.invalidate();
    }
    private static void collect(AccessibilityNodeInfo n,int depth){
        if(n==null||depth>30||items.size()>=80)return;
        if(n.isVisibleToUser()&&n.isEnabled()&&(n.isClickable()||n.isEditable())){
            Rect b=new Rect();n.getBoundsInScreen(b);CharSequence t=n.getText();if(t==null||t.length()==0)t=n.getContentDescription();
            String s=t==null?(n.isEditable()?"Input":"Control"):t.toString().trim();
            if(!b.isEmpty()&&s.length()<=48)items.add(new Item(b,s));
        }
        for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),depth+1);
    }
    static boolean moveCursorTo(AccessibilityService service,String target){
        List<AccessibilityNodeInfo> found=find(service,target);if(found.size()!=1)return false;
        Rect b=new Rect();found.get(0).getBoundsInScreen(b);if(b.isEmpty())return false;
        synchronized(items){cursorX=b.exactCenterX();cursorY=b.exactCenterY();cursorVisible=true;}
        ensureLayer(service);if(layer!=null)layer.invalidate();return true;
    }
    static boolean circleAround(AccessibilityService service,String target){
        List<AccessibilityNodeInfo> found=find(service,target);if(found.size()!=1)return false;
        Rect b=new Rect();found.get(0).getBoundsInScreen(b);if(b.isEmpty())return false;
        synchronized(items){marks.add(new Mark(1,new Rect(b),null));if(marks.size()>30)marks.remove(0);}
        ensureLayer(service);if(layer!=null)layer.invalidate();return true;
    }
    static boolean arrowBetween(AccessibilityService service,String from,String to){
        List<AccessibilityNodeInfo> a=find(service,from),b=find(service,to);if(a.size()!=1||b.size()!=1)return false;
        Rect x=new Rect(),y=new Rect();a.get(0).getBoundsInScreen(x);b.get(0).getBoundsInScreen(y);if(x.isEmpty()||y.isEmpty())return false;
        synchronized(items){marks.add(new Mark(2,x,y));if(marks.size()>30)marks.remove(0);}
        ensureLayer(service);if(layer!=null)layer.invalidate();return true;
    }
    private static List<AccessibilityNodeInfo> find(AccessibilityService service,String target){
        AccessibilityNodeInfo root=service.getRootInActiveWindow();List<AccessibilityNodeInfo> out=new ArrayList<>();if(root!=null)find(root,normalize(target),out,0);return out;
    }
    private static void find(AccessibilityNodeInfo n,String wanted,List<AccessibilityNodeInfo> out,int depth){
        if(n==null||depth>30||out.size()>1)return;CharSequence a=n.getText(),b=n.getContentDescription();
        if(n.isVisibleToUser()&&n.isEnabled()&&(normalize(a==null?"":a.toString()).equals(wanted)||normalize(b==null?"":b.toString()).equals(wanted)))out.add(n);
        for(int i=0;i<n.getChildCount();i++)find(n.getChild(i),wanted,out,depth+1);
    }
    static void hide(){
        if(manager!=null&&layer!=null)try{manager.removeView(layer);}catch(Exception ignored){}
        layer=null;manager=null;synchronized(items){items.clear();marks.clear();cursorVisible=false;cursorX=-1;cursorY=-1;}
    }
    static void clearMarks(){synchronized(items){marks.clear();}if(layer!=null)layer.invalidate();}
    private static void ensureLayer(AccessibilityService service){
        if(layer!=null)return;manager=(WindowManager)service.getSystemService(AccessibilityService.WINDOW_SERVICE);
        layer=new View(service){final Paint p=new Paint(3);protected void onDraw(Canvas c){
            super.onDraw(c);synchronized(items){
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setColor(Color.CYAN);
                for(Item item:items){c.drawRect(item.bounds,p);p.setStyle(Paint.Style.FILL);p.setTextSize(26);p.setTypeface(Typeface.DEFAULT_BOLD);c.drawText(item.label,item.bounds.left,Math.max(28,item.bounds.top-8),p);p.setStyle(Paint.Style.STROKE);}
                p.setColor(Color.YELLOW);p.setStrokeWidth(5);
                for(Mark m:marks){if(m.kind==1){Rect b=new Rect(m.a);b.inset(-12,-12);c.drawOval(new android.graphics.RectF(b),p);}else{float x1=m.a.exactCenterX(),y1=m.a.exactCenterY(),x2=m.b.exactCenterX(),y2=m.b.exactCenterY();c.drawLine(x1,y1,x2,y2,p);float angle=(float)Math.atan2(y2-y1,x2-x1),len=24;float ax=(float)(x2-len*Math.cos(angle-Math.PI/6)),ay=(float)(y2-len*Math.sin(angle-Math.PI/6)),bx=(float)(x2-len*Math.cos(angle+Math.PI/6)),by=(float)(y2-len*Math.sin(angle+Math.PI/6));c.drawLine(x2,y2,ax,ay,p);c.drawLine(x2,y2,bx,by,p);}}
                if(cursorVisible){p.setColor(Color.MAGENTA);c.drawCircle(cursorX,cursorY,25,p);c.drawLine(cursorX-38,cursorY,cursorX+38,cursorY,p);c.drawLine(cursorX,cursorY-38,cursorX,cursorY+38,p);}
            }
        }};
        layer.setWillNotDraw(false);WindowManager.LayoutParams lp=new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,android.graphics.PixelFormat.TRANSLUCENT);
        try{manager.addView(layer,lp);}catch(Exception e){layer=null;manager=null;}
    }
    private static String normalize(String s){return s==null?"":s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N} ]"," ").replaceAll("\\s+"," ").trim();}
}