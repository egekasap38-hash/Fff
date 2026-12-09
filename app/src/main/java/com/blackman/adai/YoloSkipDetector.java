package com.blackman.adai;

// Adapted from madeye/ad-skipper (MIT License); see THIRD_PARTY_LICENSES/MAD-EYE-MIT-LICENSE.txt.
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import java.io.File;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Small local YOLO11n detector; ncnn uses Vulkan when safe and CPU otherwise. */
final class YoloSkipDetector {
    private static final String PARAM="yolo.ncnn.param",BIN="yolo.ncnn.bin";
    private static final int INPUT=640,ANCHORS=8400;
    private static final float CONFIDENCE=.55f,BRAND_TOP=.80f,BRAND_LEFT=.25f,BRAND_RIGHT=.75f;
    private final Context app;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final boolean assetsReady;
    private boolean initTried,initOk;
    private volatile String backend="unavailable";
    YoloSkipDetector(Context context){
        app=context.getApplicationContext();boolean ready;
        try(java.io.InputStream a=app.getAssets().open(PARAM);java.io.InputStream b=app.getAssets().open(BIN)){ready=true;}
        catch(Throwable t){ready=false;}assetsReady=ready;
    }
    boolean isReady(){return assetsReady&&YoloNative.AVAILABLE;}
    String backend(){return backend;}
    void warmUp(){if(isReady())worker.execute(this::ensureInit);}
    Vision.Hit findSkipButton(Bitmap source){
        if(!isReady()||source==null)return null;
        Future<Vision.Hit> task=worker.submit((Callable<Vision.Hit>)()->detect(source));
        boolean interrupted=false;
        try{
            while(true){
                try{return task.get();}
                catch(InterruptedException e){interrupted=true;}
            }
        }catch(Throwable t){Store.log(app,"YOLO detect failed: "+t.getClass().getSimpleName());return null;}
        finally{if(interrupted)Thread.currentThread().interrupt();}
    }
    private Vision.Hit detect(Bitmap source){
        if(!ensureInit())return null;
        int sw=source.getWidth(),sh=source.getHeight();float scale=INPUT/(float)Math.max(sw,sh);
        int w=Math.max(1,Math.round(sw*scale)),h=Math.max(1,Math.round(sh*scale));
        float padX=(INPUT-w)/2f,padY=(INPUT-h)/2f;
        Bitmap letterbox=Bitmap.createBitmap(INPUT,INPUT,Bitmap.Config.ARGB_8888);
        Bitmap scaled=Bitmap.createScaledBitmap(source,w,h,true);
        try{
            Canvas canvas=new Canvas(letterbox);canvas.drawColor(Color.rgb(114,114,114));canvas.drawBitmap(scaled,padX,padY,null);
            float[] out=YoloNative.nativeInfer(letterbox);if(out==null||out.length<5*ANCHORS)return null;
            int scoreBase=4*ANCHORS,bestIndex=-1,validCandidates=0;
        float best=-1f,bestRaw=0f;
        for(int i=0;i<ANCHORS;i++){
            float confidence=out[scoreBase+i];
            if(confidence>bestRaw)bestRaw=confidence;
            if(confidence<CONFIDENCE)continue;
            float cx=(out[i]-padX)/scale,cy=(out[ANCHORS+i]-padY)/scale;
            float bw=out[2*ANCHORS+i]/scale,bh=out[3*ANCHORS+i]/scale;
            if(cx<0||cy<0||cx>=sw||cy>=sh||bw<=0||bh<=0)continue;
            if(bw>sw*.38f||bh>sh*.24f)continue;
            float aspect=bw/bh;
            if(aspect<.30f||aspect>8.0f)continue;
            if(cy>sh*BRAND_TOP&&cx>sw*BRAND_LEFT&&cx<sw*BRAND_RIGHT)continue;
            boolean edge=cy<sh*.34f||cy>sh*.66f||cx>sw*.76f||cx<sw*.18f;
            if(!edge)continue;
            validCandidates++;
            if(confidence>best){best=confidence;bestIndex=i;}
        }
        if(bestIndex<0){
            if(bestRaw>.20f)Store.log(app,"YOLO candidates rejected: max="+Math.round(bestRaw*100)+"%");
            return null;
        }
        float cx=(out[bestIndex]-padX)/scale,cy=(out[ANCHORS+bestIndex]-padY)/scale;
        Store.log(app,"YOLO skip candidate: confidence="+Math.round(best*100)+"% valid="+validCandidates);
        return new Vision.Hit(Math.round(cx),Math.round(cy),best*100f);
        }finally{if(scaled!=source)scaled.recycle();letterbox.recycle();}
    }
    private boolean ensureInit(){
        if(initTried)return initOk;initTried=true;
        File param=extract(PARAM),bin=extract(BIN);if(param==null||bin==null){backend="asset-error";return false;}
        try{backend=YoloNative.nativeInit(param.getAbsolutePath(),bin.getAbsolutePath());}
        catch(Throwable t){backend="native-error";Store.log(app,"YOLO init failed: "+t.getClass().getSimpleName());}
        initOk="gpu".equals(backend)||"cpu".equals(backend);Store.log(app,"YOLO backend: "+backend);return initOk;
    }
    private File extract(String name){
        try{
            File dir=new File(app.getFilesDir(),"yolo");if(!dir.exists()&&!dir.mkdirs())return null;
            File dst=new File(dir,name);
            long expected=name.endsWith(".bin")?5281612L:22638L;
            if(!dst.exists()||dst.length()!=expected){
                try(java.io.InputStream in=app.getAssets().open(name);java.io.OutputStream out=new java.io.FileOutputStream(dst)){
                    byte[] b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);
                }
            }
            return dst;
        }catch(Throwable t){Store.log(app,"YOLO asset copy failed: "+name);return null;}
    }
    void close(){
        if(!worker.isShutdown()){worker.execute(()->{if(YoloNative.AVAILABLE)try{YoloNative.nativeRelease();}catch(Throwable ignored){}});worker.shutdown();}
    }
}
