package com.friday.ai;
import android.accessibilityservice.AccessibilityService;import android.view.accessibility.*;
public class FridayAccess extends AccessibilityService {
 public static FridayAccess active;
 public void onServiceConnected(){active=this;} public void onAccessibilityEvent(AccessibilityEvent e){} public void onInterrupt(){} public void onDestroy(){active=null;super.onDestroy();}
 public boolean control(String q){if(q.equals("back")||q.equals("go back"))return performGlobalAction(GLOBAL_ACTION_BACK);if(q.equals("home")||q.equals("go home"))return performGlobalAction(GLOBAL_ACTION_HOME);int a=q.equals("scroll down")?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:q.equals("scroll up")?AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:0;return a!=0&&scroll(getRootInActiveWindow(),a,0);}
 private boolean scroll(AccessibilityNodeInfo n,int a,int d){if(n==null||d>30)return false;if(n.isScrollable()&&n.performAction(a))return true;for(int i=0;i<n.getChildCount();i++)if(scroll(n.getChild(i),a,d+1))return true;return false;}
}