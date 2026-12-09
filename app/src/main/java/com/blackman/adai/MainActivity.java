package com.blackman.adai;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    LinearLayout body;
    TextView stats, adbStatus, shellOutput;
    EditText pairCode, pairPort, connectPort, shellCommand;
    Handler handler=new Handler();
    SharedPreferences p;
    AdbController adb;

    private final AdbController.Listener adbListener = new AdbController.Listener() {
        @Override public void onStatus(String status) { if (adbStatus != null) adbStatus.setText(status); }
        @Override public void onPairingPort(int port) {
            if (pairPort != null && !pairPort.hasFocus()) pairPort.setText(port > 0 ? String.valueOf(port) : "");
        }
        @Override public void onConnectPort(int port) {
            if (connectPort != null && !connectPort.hasFocus()) connectPort.setText(port > 0 ? String.valueOf(port) : "");
        }
        @Override public void onShellOutput(String output) { if (shellOutput != null) shellOutput.setText(output); }
    };

    final Runnable refresh=new Runnable(){
        public void run(){
            if(stats!=null){
                String foreground=p.getString("foreground","");
                stats.setText("Algılanan: "+p.getInt("seen",0)+" | Kapanan: "+p.getInt("closed",0)
                    +"\nYönlendirme: "+p.getInt("redirects",0)
                    +"\nErişilebilirlik: "+(serviceEnabled()?"Açık":"Kapalı")
                    +"\nÖn plandaki uygulama: "+(foreground.isEmpty()?"Henüz algılanmadı":foreground)
                    +"\nUygulamaya özel kural: "+(foreground.isEmpty()?0:RuleStore.count(MainActivity.this,foreground))
                    +"\nYOLO: "+(p.getBoolean("yolo",true)?"Açık":"Kapalı")
                    +"\nDahili ADB: "+(adb!=null&&adb.isConnected()?"Bağlı":(adb!=null&&adb.isPaired()?"Eşleştirilmiş":"Bağlı değil")));
            }
            handler.postDelayed(this,1000);
        }
    };

    boolean serviceEnabled(){
        String v=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return v!=null&&v.toLowerCase(Locale.ROOT).contains(getPackageName().toLowerCase(Locale.ROOT)+"/");
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void section(String s){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(17);t.setTextColor(Color.rgb(100,190,255));
        t.setPadding(0,dp(20),0,dp(7));body.addView(t);
    }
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
    int portValue(EditText field){
        try { return Integer.parseInt(field.getText().toString().trim()); }
        catch (Exception ignored) { return -1; }
    }

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        p=Store.prefs(this);
        adb=AdbController.getInstance(getApplicationContext());
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(Color.rgb(16,16,16));
        body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(22),dp(28),dp(22),dp(35));
        scroll.addView(body);setContentView(scroll);

        label("BLACKMAN / AD AI",29);
        label("V0.9 • EMBEDDED WIRELESS ADB • ANDROID 11+",13);
        stats=new TextView(this);stats.setTextColor(Color.WHITE);stats.setTextSize(15);body.addView(stats);
        label("Ön planda açık olan uygulamayı otomatik algılar. Reklam analizi cihaz üzerinde yapılır; ekran görüntüleri kaydedilmez veya gönderilmez.",14);
        button("Erişilebilirlik iznini aç",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        section("DAHİLİ WIRELESS ADB");
        adbStatus=new TextView(this);adbStatus.setTextColor(Color.rgb(120,220,160));adbStatus.setTextSize(14);
        adbStatus.setText("ADB servisleri aranıyor…");body.addView(adbStatus);
        label("Shizuku benzeri eşleştirme bu APK'nın içindedir. Aynı telefonda Geliştirici seçenekleri → Kablosuz hata ayıklama özelliğini aç. İlk eşleştirme Android tarafından onaylanır.",13);
        button("Kablosuz hata ayıklama ayarlarını aç",this::openWirelessSettings);
        pairPort=field("Eşleştirme portu (otomatik bulunur)",InputType.TYPE_CLASS_NUMBER);body.addView(pairPort);
        pairCode=field("6 haneli eşleştirme kodu",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);body.addView(pairCode);
        button("ADB ile eşleştir",()->{
            String pin=pairCode.getText().toString().trim();
            if(pin.length()!=6){toast("Kablosuz hata ayıklama ekranındaki 6 haneli kodu gir.");return;}
            adb.pair(pin,portValue(pairPort));
        });
        connectPort=field("ADB bağlantı portu (otomatik bulunur)",InputType.TYPE_CLASS_NUMBER);body.addView(connectPort);
        button("ADB'ye bağlan / yeniden bağlan",()->adb.connect(portValue(connectPort)));
        button("ADB servislerini yeniden tara",()->adb.startDiscovery(adbListener));
        button("ADB bağlantısını kes",()->adb.disconnect());
        shellCommand=field("ADB Shell komutu (örn. getprop ro.product.model)",InputType.TYPE_CLASS_TEXT);body.addView(shellCommand);
        button("Shell komutunu çalıştır",()->{
            String command=shellCommand.getText().toString().trim();
            if(command.isEmpty()){toast("Önce bir ADB Shell komutu yaz.");return;}
            adb.runShell(command,(output,error)->{
                if(error!=null)toast("Komut hatası: "+(error.getMessage()==null?error.getClass().getSimpleName():error.getMessage()));
            });
        });
        shellOutput=new TextView(this);shellOutput.setTextColor(Color.WHITE);shellOutput.setTextSize(12);
        shellOutput.setTextIsSelectable(true);shellOutput.setPadding(dp(10),dp(10),dp(10),dp(10));
        shellOutput.setBackgroundColor(Color.rgb(30,30,30));body.addView(shellOutput);

        section("REKLAM KAPATMA");
        label("Uygulama seçimi gerekmez. O an ekranda açık olan uygulama otomatik izlenir; arka plandaki uygulamalara dokunulmaz.",14);
        button("Açık uygulamaya özel kural ekle",this::addRule);
        button("Özel kuralları yönet / sil",this::manageRules);
        toggle("Otomatik kapatma","enabled",false);
        toggle("Önce Android geri tuşunu dene","backFirst",true);
        toggle("Yönlendirme sonrası geri dön","redirect",true);
        toggle("Görsel X + yerel OCR","vision",true);
        toggle("YOLO11n görsel buton algılama","yolo",true);
        button("Yerel reklam testi (reklam ağı yok)",()->{
            p.edit().putBoolean("demoMode",true).putBoolean("enabled",true).apply();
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
        label("Özel koordinat kuralı yalnız reklam göstergesi algılandığında kullanılır. Yükle / satın al gibi reklam düğmeleri kapatma hedefi sayılmaz.",13);
    }

    private void openWirelessSettings(){
        Intent intent=new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        intent.putExtra(":settings:fragment_args_key","toggle_adb_wireless");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{startActivity(intent);}catch(Throwable error){
            try{startActivity(new Intent(Settings.ACTION_SETTINGS));}
            catch(Throwable ignored){toast("Geliştirici seçeneklerini Ayarlar içinden aç.");}
        }
    }
    private void requestNearbyAndDiscover(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.NEARBY_WIFI_DEVICES},701);
        else adb.startDiscovery(adbListener);
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if(requestCode==701){
            adb.startDiscovery(adbListener);
            if(grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED)toast("Yakındaki Wi-Fi cihazları izni verildi.");
            else toast("Otomatik port keşfi kapalı olabilir; portları elle girebilirsin.");
        }
    }
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}

    void addRule(){
        String pkg=p.getString("foreground","");
        if(pkg.isEmpty()){Toast.makeText(this,"Önce reklamın bulunduğu uygulamayı aç; otomatik algılanmasını bekle.",Toast.LENGTH_SHORT).show();return;}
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
        String pkg=p.getString("foreground","");
        if(pkg.isEmpty()){Toast.makeText(this,"Önce reklamın bulunduğu uygulamayı aç; otomatik algılanmasını bekle.",Toast.LENGTH_SHORT).show();return;}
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
    @Override protected void onResume(){
        super.onResume();
        p.edit().putBoolean("demoMode",false).putString("foreground","").apply();
        handler.removeCallbacks(refresh);handler.post(refresh);
        requestNearbyAndDiscover();
    }
    @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
}
