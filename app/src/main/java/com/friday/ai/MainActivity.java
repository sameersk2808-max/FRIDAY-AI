package com.friday.ai;
import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
public class MainActivity extends Activity {
 public void onCreate(Bundle state) {
  super.onCreate(state);
  LinearLayout layout = new LinearLayout(this);
  layout.setOrientation(LinearLayout.VERTICAL);
  layout.setGravity(Gravity.CENTER);
  layout.setPadding(40,40,40,40);
  layout.setBackgroundColor(0xFF101522);
  TextView title = new TextView(this);
  title.setText("F.R.I.D.A.Y.");
  title.setTextSize(36);
  title.setTextColor(0xFF62D9FF);
  title.setGravity(Gravity.CENTER);
  layout.addView(title);
  TextView status = new TextView(this);
  status.setText("AI assistant setup in progress");
  status.setTextColor(0xFFFFFFFF);
  status.setGravity(Gravity.CENTER);
  layout.addView(status);
  setContentView(layout);
 }
}