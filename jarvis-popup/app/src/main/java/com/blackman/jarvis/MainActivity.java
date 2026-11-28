package com.blackman.jarvis;
import android.app.*;
import android.content.*;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.graphics.Color;
import android.view.*;
import android.widget.*;

public class MainActivity extends Activity {
    private static final int CAPTURE=7;
    private TextView status;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=new LinearLayout(this); root.setOrientation(1);root.setPadding(dp(24),dp(36),dp(24),dp(24));root.setBackgroundColor(0xff11151d);
        TextView title=new TextView(this);title.setText("BLACKMAN / JARVIS");title.setTextSize(26);title.setTextColor(Color.WHITE);root.addView(title);
        status=new TextView(this);status.setTextColor(0xffa8b4c8);status.setPadding(0,dp(16),0,dp(16));root.addView(status);
        Button permission=new Button(this);permission.setText("Ekran üzerinde gösterme izni");permission.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));root.addView(permission);
        Button start=new Button(this);start.setText("Yüzen paneli aç");start.setOnClickListener(v->{if(!Settings.canDrawOverlays(this)){status.setText("Önce ekran üzerinde gösterme izni ver.");return;}startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),CAPTURE);});root.addView(start);
        Button stop=new Button(this);stop.setText("Paneli kapat");stop.setOnClickListener(v->stopService(new Intent(this,PopupService.class)));root.addView(stop);
        TextView info=new TextView(this);info.setTextColor(0xffa8b4c8);info.setPadding(0,dp(24),0,0);info.setText("API kullanılmaz. Başlat ekranı kaydeder, mesajı panoya kopyalar ve Gemini Web'i açar. Görseli Gemini'ye elle ekle ve mesajı gönder. Otomatik oyun kontrolü yoktur.");root.addView(info);setContentView(root);
    }
    @Override protected void onResume(){super.onResume();if(status!=null)status.setText(Settings.canDrawOverlays(this)?"Panel izni hazır.":"Panel izni gerekli.");}
    @Override protected void onActivityResult(int r,int c,Intent data){super.onActivityResult(r,c,data);if(r==CAPTURE){if(c!=RESULT_OK||data==null){status.setText("Ekran yakalama izni verilmedi.");return;}Intent i=new Intent(this,PopupService.class);i.putExtra("result",c);i.putExtra("data",data);startForegroundService(i);moveTaskToBack(true);}}
    int dp(int d){return (int)(getResources().getDisplayMetrics().density*d+.5f);}
}