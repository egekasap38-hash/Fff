package com.blackman.adai;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    LinearLayout body;
    TextView stats;
    Handler handler=new Handler();
    SharedPreferences p;
    final Runnable refresh=new Runnable(){
        public void run(){
            if(stats!=null){
                String target=p.getString("target","Seçilmedi");
                stats.setText("Algılanan: "+p.getInt("seen",0)+" | Kapanan: "+p.getInt("closed",0)
                    +"\nYönlendirme: "+p.getInt("redirects",0)
                    +"\nServis: "+(serviceEnabled()?"İzin açık":"İzin kapalı")
                    +"\nHedef: "+target
                    +"\nÖzel kural: "+RuleStore.count(MainActivity.this,target)
                    +"\nYOLO: "+(p.getBoolean("yolo",true)?"Açık":"Kapalı"));
            }
            handler.postDelayed(this,1000);
        }
    };
    boolean serviceEnabled(){
        String v=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return v!=null&&v.toLowerCase(Locale.ROOT).contains(getPackageName().toLowerCase(Locale.ROOT)+"/");
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void label(String s,int size){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(Color.WHITE);
        t.setPadding(0,dp(8),0,dp(8));body.addView(t);
    }
    void button(String s,Runnable r){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);body.addView(b);b.setOnClickListener(v->r.run());
    }
    void toggle(String text,String key,boolean def){
        Switch sw=new Switch(this);sw.setText(text);sw.setTextColor(Color.WHITE);
        sw.setChecked(p.getBoolean(key,def));sw.setPadding(0,dp(8),0,dp(8));body.addView(sw);
        sw.setOnCheckedChangeListener((v,on)->{p.edit().putBoolean(key,on).apply();Store.log(this,key+"="+on);});
    }
    EditText field(String hint,int type){
        EditText e=new EditText(this);e.setHint(hint);e.setTextColor(Color.WHITE);e.setHintTextColor(Color.LTGRAY);
        e.setSingleLine(true);e.setInputType(type);return e;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);p=Store.prefs(this);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(Color.rgb(16,16,16));
        body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(22),dp(38),dp(22),dp(35));
        scroll.addView(body);setContentView(scroll);
        label("BLACKMAN / AD AI",29);label("V0.3 • NODE + OCR + YOLO + SAFE BACK",14);
        stats=new TextView(this);stats.setTextColor(Color.WHITE);stats.setTextSize(16);body.addView(stats);
        label("Reklam motoru yalnız seçtiğin uygulamada çalışır. Ekran görüntüleri kaydedilmez ve dışarı gönderilmez.",14);
        button("1. Erişilebilirlik iznini aç",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        button("2. Hedef uygulama seç",this::selectTarget);
        button("3. Uygulamaya özel kural ekle",this::addRule);
        button("Özel kuralları yönet / sil",this::manageRules);
        toggle("Otomatik kapatma","enabled",false);
        toggle("Önce Android geri tuşunu dene","backFirst",true);
        toggle("Yönlendirme sonrası geri dön","redirect",true);
        toggle("Görsel X + yerel OCR","vision",true);
        toggle("YOLO11n görsel buton algılama","yolo",true);
        button("Yerel reklam testi (reklam ağı yok)",()->{
            p.edit().putString("target",getPackageName()).putBoolean("enabled",true).apply();
            startActivity(new Intent(this,DemoActivity.class));
        });
        button("İşlem kayıtlarını görüntüle",()->{
            TextView t=new TextView(this);t.setText(Store.read(this));t.setTextIsSelectable(true);
            ScrollView sv=new ScrollView(this);sv.addView(t);
            new AlertDialog.Builder(this).setTitle("İşlem kayıtları").setView(sv).setPositiveButton("Kapat",null).show();
        });
        button("Log paylaş",()->{
            Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,Store.read(this));
            startActivity(Intent.createChooser(i,"Log paylaş"));
        });
        label("Algılama sırası: erişilebilirlik ID/metin → reklam kanıtı ve geri sayım → yerel OCR → YOLO → X şablonu. Yanlış tıklamayı azaltmak için görsel hedef iki karede doğrulanır.",13);
        label("Özel koordinat kuralı yalnız reklam göstergesi algılandığında kullanılır. Reklam içindeki yükle / satın al düğmeleri hedef alınmaz.",13);
    }
    void selectTarget(){
        Intent i=new Intent(Intent.ACTION_MAIN);i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps=getPackageManager().queryIntentActivities(i,0);
        TreeMap<String,String> list=new TreeMap<>();
        for(ResolveInfo ri:apps){
            String pkg=ri.activityInfo.packageName;
            if(!pkg.equals(getPackageName())&&!Rules.redirect(pkg)&&!pkg.equals("com.android.settings")&&!pkg.equals("com.android.systemui"))
                list.put(ri.loadLabel(getPackageManager())+" ("+pkg+")",pkg);
        }
        String[] names=list.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Otomasyon için uygulama seç")
            .setItems(names,(d,n)->{
                p.edit().putString("target",list.get(names[n])).apply();
                Store.log(this,"Selected target: "+list.get(names[n]));
            }).setNegativeButton("İptal",null).show();
    }
    void addRule(){
        String pkg=p.getString("target","");
        if(pkg.isEmpty()){Toast.makeText(this,"Önce hedef uygulamayı seç.",Toast.LENGTH_SHORT).show();return;}
        LinearLayout form=new LinearLayout(this);form.setOrientation(1);form.setPadding(dp(18),dp(8),dp(18),0);
        EditText id=field("Buton kaynak ID (opsiyonel)",InputType.TYPE_CLASS_TEXT);
        EditText text=field("Buton yazısı / açıklaması (opsiyonel)",InputType.TYPE_CLASS_TEXT);
        EditText x=field("X koordinatı yüzde 0-100 (opsiyonel)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText y=field("Y koordinatı yüzde 0-100 (opsiyonel)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        form.addView(id);form.addView(text);form.addView(x);form.addView(y);
        new AlertDialog.Builder(this).setTitle("Özel reklam kuralı\n"+pkg).setView(form)
            .setPositiveButton("Kaydet",(d,w)->{
                try{
                    String xs=x.getText().toString().trim(),ys=y.getText().toString().trim();
                    if(xs.isEmpty()!=ys.isEmpty())throw new IllegalArgumentException("Koordinat için hem X hem Y gir.");
                    Float xf=xs.isEmpty()?null:Float.parseFloat(xs),yf=ys.isEmpty()?null:Float.parseFloat(ys);
                    RuleStore.add(this,pkg,id.getText().toString(),text.getText().toString(),xf,yf);
                    Toast.makeText(this,"Özel kural kaydedildi.",Toast.LENGTH_SHORT).show();
                    Store.log(this,"Custom rule added for "+pkg);
                }catch(Exception e){Toast.makeText(this,e.getMessage()==null?"Kural kaydedilemedi.":e.getMessage(),Toast.LENGTH_LONG).show();}
            }).setNegativeButton("İptal",null).show();
    }
    void manageRules(){
        String pkg=p.getString("target","");
        if(pkg.isEmpty()){Toast.makeText(this,"Önce hedef uygulamayı seç.",Toast.LENGTH_SHORT).show();return;}
        List<RuleStore.Rule> all=RuleStore.all(this);
        ArrayList<Integer> indexes=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        for(int i=0;i<all.size();i++)if(all.get(i).packageName.equals(pkg)){indexes.add(i);labels.add(all.get(i).label());}
        if(labels.isEmpty()){new AlertDialog.Builder(this).setTitle("Özel kurallar").setMessage("Bu uygulama için kayıtlı kural yok.").setPositiveButton("Kapat",null).show();return;}
        String[] items=labels.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Silmek için kurala dokun").setItems(items,(d,which)->{
            new AlertDialog.Builder(this).setMessage("Bu özel kural silinsin mi?")
                .setPositiveButton("Sil",(dd,ww)->{RuleStore.remove(this,indexes.get(which));Store.log(this,"Custom rule removed for "+pkg);Toast.makeText(this,"Kural silindi.",Toast.LENGTH_SHORT).show();})
                .setNegativeButton("İptal",null).show();
        }).setNegativeButton("Kapat",null).show();
    }
    @Override protected void onResume(){super.onResume();handler.removeCallbacks(refresh);handler.post(refresh);}
    @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
}
