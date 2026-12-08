package com.blackman.adai;
import android.app.*;import android.os.*;import android.widget.*;import android.graphics.Color;import android.view.Gravity;
public class DemoActivity extends Activity{
 Handler h=new Handler();int remaining=8;TextView marker,count;Button close;boolean finished;
 @Override public void onCreate(Bundle b){super.onCreate(b);LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setGravity(Gravity.CENTER);l.setPadding(24,24,24,24);l.setBackgroundColor(Color.BLACK);setContentView(l);marker=new TextView(this);marker.setText("Test ad");marker.setTextColor(Color.WHITE);marker.setTextSize(30);l.addView(marker);count=new TextView(this);count.setTextColor(Color.WHITE);count.setTextSize(22);l.addView(count);close=new Button(this);close.setText("Close ad");close.setEnabled(false);l.addView(close);close.setOnClickListener(v->finishDemo());h.post(tick);}
 final Runnable tick=new Runnable(){public void run(){if(finished)return;if(remaining>0){count.setText("Close ad in "+remaining+" seconds");remaining--;h.postDelayed(this,1000);}else{count.setText("Ready");close.setEnabled(true);}}};
 void finishDemo(){finished=true;marker.setText("Test tamamlandı");count.setText("Kapatma işlemi başarılı");close.setVisibility(android.view.View.GONE);}
 @Override public void onBackPressed(){if(close.isEnabled()&&!finished)finishDemo();else super.onBackPressed();}
 @Override protected void onDestroy(){h.removeCallbacks(tick);super.onDestroy();}
}
