package com.blackman.jarvis;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.display.*;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.OutputStream;
import java.nio.ByteBuffer;

public class PopupService extends Service {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WindowManager wm;private LinearLayout bar,editor;private WindowManager.LayoutParams barParams;
    private MediaProjection projection;private VirtualDisplay display;private ImageReader reader;
    private boolean pending=false,preparing=false;private int generation=0;private String message="";
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(i==null){stopSelf();return START_NOT_STICKY;}
        if(projection!=null)return START_NOT_STICKY;
        NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("jarvis","JARVIS ekran paneli",NotificationManager.IMPORTANCE_LOW));
        startForeground(1,new Notification.Builder(this,"jarvis").setSmallIcon(R.drawable.ic_jarvis).setContentTitle("BlackMan JARVIS").setContentText("Ekran paneli hazır").setOngoing(true).build(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        try{
            Intent data=i.getParcelableExtra("data");projection=getSystemService(MediaProjectionManager.class).getMediaProjection(i.getIntExtra("result",0),data);
            if(projection==null){stopSelf();return START_NOT_STICKY;}
            projection.registerCallback(new MediaProjection.Callback(){@Override public void onStop(){stopSelf();}},handler);
            wm=getSystemService(WindowManager.class);message=getSharedPreferences("jarvis",MODE_PRIVATE).getString("message","");createCapture();showBar();
        }catch(Exception e){Toast.makeText(this,"Panel açılamadı: "+e.getMessage(),Toast.LENGTH_LONG).show();stopSelf();}
        return START_NOT_STICKY;
    }
    int dp(int d){return (int)(getResources().getDisplayMetrics().density*d+.5f);}
    GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    TextView chip(String label,int color,Runnable action){TextView v=new TextView(this);v.setText(label);v.setTextSize(14);v.setTextColor(Color.WHITE);v.setGravity(Gravity.CENTER);v.setPadding(dp(12),dp(12),dp(12),dp(12));v.setBackground(bg(color,12));v.setOnClickListener(w->action.run());return v;}
    WindowManager.LayoutParams params(int width,int height,int flags){WindowManager.LayoutParams p=new WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,flags,PixelFormat.TRANSLUCENT);p.gravity=Gravity.TOP|Gravity.START;return p;}
    private View.OnTouchListener panelDrag(){return new View.OnTouchListener(){
        float sx,sy;int x,y;boolean moved;int slop=ViewConfiguration.get(PopupService.this).getScaledTouchSlop();
        public boolean onTouch(View v,MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:sx=e.getRawX();sy=e.getRawY();x=barParams.x;y=barParams.y;moved=false;v.setPressed(true);return true;
                case MotionEvent.ACTION_MOVE:float dx=e.getRawX()-sx,dy=e.getRawY()-sy;if(!moved&&Math.hypot(dx,dy)>slop){moved=true;v.setPressed(false);}if(moved){barParams.x=x+Math.round(dx);barParams.y=y+Math.round(dy);clampPanel();wm.updateViewLayout(bar,barParams);}return true;
                case MotionEvent.ACTION_UP:v.setPressed(false);if(moved){getSharedPreferences("jarvis",MODE_PRIVATE).edit().putInt("panel_x",barParams.x).putInt("panel_y",barParams.y).apply();}else v.performClick();return true;
                case MotionEvent.ACTION_CANCEL:v.setPressed(false);return true;
                default:return true;
            }
        }
    };}
    void clampPanel(){Rect b=wm.getCurrentWindowMetrics().getBounds();barParams.x=Math.max(0,Math.min(Math.max(0,b.width()-bar.getWidth()),barParams.x));barParams.y=Math.max(0,Math.min(Math.max(0,b.height()-bar.getHeight()),barParams.y));}
    private class Symbol extends View{
        final int kind;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Symbol(int k,String label,int color,Runnable action){super(PopupService.this);kind=k;setContentDescription(label);setFocusable(true);setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44ffffff),bg(color,12),null));setOnClickListener(v->action.run());setOnTouchListener(panelDrag());}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();c.translate(getWidth()/2f-dp(12),getHeight()/2f-dp(12));c.scale(dp(24)/24f,dp(24)/24f);paint.setColor(0xfff1f5f9);paint.setStrokeWidth(1.8f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStyle(Paint.Style.FILL);
            if(kind==0){Path p=new Path();p.moveTo(7,4);p.lineTo(20,12);p.lineTo(7,20);p.close();c.drawPath(p,paint);}
            else if(kind==1)c.drawRoundRect(5,5,19,19,2,2,paint);
            else{paint.setStyle(Paint.Style.STROKE);Path p=new Path();p.moveTo(4,5);p.lineTo(20,5);p.quadTo(22,5,22,7);p.lineTo(22,15);p.quadTo(22,17,20,17);p.lineTo(10,17);p.lineTo(4,21);p.lineTo(4,17);p.quadTo(2,17,2,15);p.lineTo(2,7);p.quadTo(2,5,4,5);c.drawPath(p,paint);c.drawLine(7,9,17,9,paint);c.drawLine(7,13,14,13,paint);}c.restore();
        }
    }
    void showBar(){
        bar=new LinearLayout(this);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(4),dp(4),dp(4),dp(4));bar.setBackground(bg(0xf51a2230,16));bar.setElevation(dp(8));
        String[] labels={"Başlat","Durdur","Mesaj"};int[] colors={0xff176448,0xff78333e,0xff314c77};Runnable[] actions={this::startCapture,this::cancel,this::showEditor};
        for(int i=0;i<3;i++){Symbol icon=new Symbol(i,labels[i],colors[i],actions[i]);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(46),dp(46));if(i>0)lp.leftMargin=dp(4);bar.addView(icon,lp);}
        bar.setOnTouchListener(panelDrag());barParams=params(-2,-2,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        SharedPreferences prefs=getSharedPreferences("jarvis",MODE_PRIVATE);barParams.x=prefs.getInt("panel_x",dp(12));barParams.y=prefs.getInt("panel_y",dp(100));wm.addView(bar,barParams);bar.post(()->{if(bar!=null){clampPanel();wm.updateViewLayout(bar,barParams);}});
    }
    void showEditor(){if(editor!=null)return;editor=new LinearLayout(this);editor.setOrientation(1);editor.setPadding(dp(16),dp(16),dp(16),dp(16));editor.setBackground(bg(0xff202a38,18));
        TextView title=new TextView(this);title.setText("JARVIS • Mesaj");title.setTextColor(Color.WHITE);title.setTextSize(20);editor.addView(title);
        EditText input=new EditText(this);input.setTextColor(Color.WHITE);input.setHintTextColor(0xffa8b4c8);input.setHint("Görevini yaz…");input.setText(message);input.setMinLines(3);input.setGravity(Gravity.TOP);editor.addView(input,new LinearLayout.LayoutParams(-1,-2));
        editor.addView(chip("Kaydet",0xff334b70,()->{message=input.getText().toString();getSharedPreferences("jarvis",MODE_PRIVATE).edit().putString("message",message).apply();closeEditor();}));editor.addView(chip("Vazgeç",0xff414957,this::closeEditor));
        int width=Math.min(dp(360),wm.getCurrentWindowMetrics().getBounds().width()-dp(24));WindowManager.LayoutParams p=params(width,-2,WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);p.gravity=Gravity.CENTER;p.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;wm.addView(editor,p);input.requestFocus();
    }
    void closeEditor(){if(editor!=null){wm.removeView(editor);editor=null;}}
    void createCapture(){Rect b=wm.getMaximumWindowMetrics().getBounds();int w=b.width(),h=b.height();reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,3);display=projection.createVirtualDisplay("JARVIS-screen",w,h,getResources().getDisplayMetrics().densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);reader.setOnImageAvailableListener(r->{try(Image im=r.acquireLatestImage()){if(im!=null&&pending)saveFrame(im);}catch(Exception e){fail("Ekran alınamadı: "+e.getMessage());}},handler);}
    void startCapture(){if(message.trim().isEmpty()){showEditor();return;}if(pending||preparing)return;preparing=true;closeEditor();bar.setVisibility(View.INVISIBLE);int token=++generation;handler.postDelayed(()->{if(token!=generation)return;preparing=false;pending=true;handler.postDelayed(()->{if(token==generation&&pending)fail("Yeni ekran görüntüsü gelmedi.");},4000);},350);}
    void saveFrame(Image im)throws Exception{pending=false;generation++;Image.Plane p=im.getPlanes()[0];ByteBuffer buffer=p.getBuffer();int w=im.getWidth(),h=im.getHeight(),stride=p.getRowStride()/p.getPixelStride();Bitmap padded=Bitmap.createBitmap(stride,h,Bitmap.Config.ARGB_8888);padded.copyPixelsFromBuffer(buffer);Bitmap clean=Bitmap.createBitmap(padded,0,0,w,h);
        ContentValues cv=new ContentValues();cv.put(MediaStore.Images.Media.DISPLAY_NAME,"JARVIS-"+System.currentTimeMillis()+".png");cv.put(MediaStore.Images.Media.MIME_TYPE,"image/png");cv.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/BlackManJARVIS");cv.put(MediaStore.Images.Media.IS_PENDING,1);Uri uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,cv);if(uri==null)throw new IllegalStateException("Galeri dosyası oluşturulamadı");
        try{try(OutputStream os=getContentResolver().openOutputStream(uri)){if(os==null||!clean.compress(Bitmap.CompressFormat.PNG,100,os))throw new IllegalStateException("PNG kaydedilemedi");}cv.clear();cv.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(uri,cv,null,null);}catch(Exception e){getContentResolver().delete(uri,null,null);throw e;}finally{if(clean!=padded)clean.recycle();padded.recycle();}
        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("JARVIS mesajı",message));bar.setVisibility(View.VISIBLE);Toast.makeText(this,"Ekran kaydedildi. Gemini'de resmi ekleyip mesajı gönder.",Toast.LENGTH_LONG).show();Intent web=new Intent(Intent.ACTION_VIEW,Uri.parse("https://gemini.google.com/app"));web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);try{startActivity(web);}catch(Exception e){Toast.makeText(this,"Gemini Web'i tarayıcıdan aç.",Toast.LENGTH_LONG).show();}
    }
    void fail(String s){cancel();Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void cancel(){generation++;pending=false;preparing=false;if(bar!=null)bar.setVisibility(View.VISIBLE);closeEditor();}
    @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);pending=false;closeEditor();if(bar!=null){wm.removeView(bar);bar=null;}if(display!=null)display.release();if(reader!=null)reader.close();if(projection!=null){projection.stop();projection=null;}stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}