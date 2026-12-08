package com.blackman.adai;
import android.app.*;import android.content.*;import android.content.pm.*;import android.graphics.Color;import android.os.*;import android.provider.Settings;import android.widget.*;import java.util.*;
public class MainActivity extends Activity {
 LinearLayout body;TextView stats;Handler handler=new Handler();SharedPreferences p;
 final Runnable refresh=new Runnable(){public void run(){if(stats!=null)stats.setText("Algılanan: "+p.getInt("seen",0)+" | Tahmini kapanan: "+p.getInt("closed",0)+"\nYönlendirme: "+p.getInt("redirects",0)+"\nServis: "+(serviceEnabled()?"İzin açık":"İzin kapalı")+"\nHedef: "+p.getString("target","Seçilmedi"));handler.postDelayed(this,1000);}};
 boolean serviceEnabled(){String v=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);return v!=null&&v.toLowerCase(Locale.ROOT).contains(getPackageName().toLowerCase(Locale.ROOT)+"/");}
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 void label(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(Color.WHITE);t.setPadding(0,dp(8),0,dp(8));body.addView(t);}
 void button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);body.addView(b);b.setOnClickListener(v->r.run());}
 void toggle(String text,String key,boolean def){Switch sw=new Switch(this);sw.setText(text);sw.setTextColor(Color.WHITE);sw.setChecked(p.getBoolean(key,def));sw.setPadding(0,dp(8),0,dp(8));body.addView(sw);sw.setOnCheckedChangeListener((v,on)->{p.edit().putBoolean(key,on).apply();Store.log(this,key+"="+on);});}
 @Override public void onCreate(Bundle b){super.onCreate(b);p=Store.prefs(this);ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(Color.rgb(16,16,16));body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(22),dp(38),dp(22),dp(35));scroll.addView(body);setContentView(scroll);
 label("BLACKMAN / AD AI",29);label("V0.2 TEST • Görsel X + OCR",15);stats=new TextView(this);stats.setTextColor(Color.WHITE);stats.setTextSize(17);body.addView(stats);
 label("Yalnız seçtiğin uygulamada çalışır. Ekran içeriği internete gönderilmez. Her reklam desteklenmeyebilir.",14);
 button("1. Erişilebilirlik iznini aç",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
 button("2. Hedef uygulama seç",this::selectTarget);
 toggle("3. Otomatik kapatma","enabled",false);toggle("Önce Android geri tuşu","backFirst",true);toggle("Yönlendirme sonrası geri dön","redirect",true);toggle("Görsel X ve yerel OCR","vision",true);
 button("Yerel reklam testi (reklam ağı yok)",()->{p.edit().putString("target",getPackageName()).putBoolean("enabled",true).apply();startActivity(new Intent(this,DemoActivity.class));});
 button("İşlem kayıtlarını görüntüle",()->{TextView t=new TextView(this);t.setText(Store.read(this));t.setTextIsSelectable(true);ScrollView sv=new ScrollView(this);sv.addView(t);new AlertDialog.Builder(this).setTitle("İşlem kayıtları").setView(sv).setPositiveButton("Kapat",null).show();});
 button("Log paylaş",()->{Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,Store.read(this));startActivity(Intent.createChooser(i,"Log paylaş"));});
 label("Görsel analiz yalnız hedef uygulamada yapılır; ekran görüntüleri kaydedilmez. YOLO / Shizuku henüz yok.",13);}
 void selectTarget(){Intent i=new Intent(Intent.ACTION_MAIN);i.addCategory(Intent.CATEGORY_LAUNCHER);List<ResolveInfo> apps=getPackageManager().queryIntentActivities(i,0);TreeMap<String,String> list=new TreeMap<>();for(ResolveInfo ri:apps){String pkg=ri.activityInfo.packageName;if(!pkg.equals(getPackageName())&&!Rules.redirect(pkg)&&!pkg.equals("com.android.settings")&&!pkg.equals("com.android.systemui"))list.put(ri.loadLabel(getPackageManager())+" ("+pkg+")",pkg);}String[] names=list.keySet().toArray(new String[0]);new AlertDialog.Builder(this).setTitle("Otomasyon için uygulama seç").setItems(names,(d,n)->{p.edit().putString("target",list.get(names[n])).apply();Store.log(this,"Selected target: "+list.get(names[n]));}).setNegativeButton("İptal",null).show();}
 @Override protected void onResume(){super.onResume();handler.removeCallbacks(refresh);handler.post(refresh);}
 @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
}
