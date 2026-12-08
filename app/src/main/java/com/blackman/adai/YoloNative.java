package com.blackman.adai;
import android.graphics.Bitmap;
/** JNI bridge for the bundled, local ncnn skip-button detector. */
final class YoloNative {
    static final boolean AVAILABLE;
    static { boolean ok; try { System.loadLibrary("yolo_jni"); ok=true; } catch(Throwable t) { ok=false; } AVAILABLE=ok; }
    private YoloNative(){}
    static native String nativeInit(String paramPath,String binPath);
    static native float[] nativeInfer(Bitmap bitmap);
    static native void nativeRelease();
}
