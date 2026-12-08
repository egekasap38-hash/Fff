// Adapted from madeye/ad-skipper (MIT License); see THIRD_PARTY_LICENSES/MAD-EYE-MIT-LICENSE.txt.
#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <cstring>
#include <string>
#include <vector>
#include <strings.h>
#include "net.h"
#include "gpu.h"
#define LOG_TAG "BlackManYolo"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,LOG_TAG,__VA_ARGS__)
namespace {
constexpr int INPUT=640,ANCHORS=8400,CHANNELS=5;
ncnn::Net* g_net=nullptr;
std::string g_backend="none";
void releaseEngine(){delete g_net;g_net=nullptr;g_backend="none";}
bool loadModel(const char* param,const char* bin,bool vulkan){
    releaseEngine();g_net=new ncnn::Net();g_net->opt.use_vulkan_compute=vulkan;g_net->opt.num_threads=4;
    if(g_net->load_param(param)!=0||g_net->load_model(bin)!=0){releaseEngine();return false;}
    g_backend=vulkan?"gpu":"cpu";return true;
}
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_blackman_adai_YoloNative_nativeInit(JNIEnv* env,jclass,jstring jparam,jstring jbin){
    const char* param=env->GetStringUTFChars(jparam,nullptr);const char* bin=env->GetStringUTFChars(jbin,nullptr);
    int count=ncnn::get_gpu_count();bool usable=false;
    if(count>0){
        const ncnn::GpuInfo& info=ncnn::get_gpu_info(0);const char* name=info.device_name();
        usable=(info.type()==0||info.type()==1)&&!strcasestr(name,"gfxstream")&&!strcasestr(name,"swiftshader")&&!strcasestr(name,"llvmpipe");
        LOGI("Vulkan device=%s type=%d usable=%d",name,info.type(),(int)usable);
    }
    bool ok=usable&&loadModel(param,bin,true);if(!ok)ok=loadModel(param,bin,false);
    env->ReleaseStringUTFChars(jparam,param);env->ReleaseStringUTFChars(jbin,bin);
    if(!ok)return env->NewStringUTF("error");LOGI("YOLO backend=%s",g_backend.c_str());return env->NewStringUTF(g_backend.c_str());
}
extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_blackman_adai_YoloNative_nativeInfer(JNIEnv* env,jclass,jobject bitmap){
    if(!g_net)return nullptr;AndroidBitmapInfo info;
    if(AndroidBitmap_getInfo(env,bitmap,&info)!=ANDROID_BITMAP_RESULT_SUCCESS)return nullptr;
    if(info.width!=INPUT||info.height!=INPUT||info.format!=ANDROID_BITMAP_FORMAT_RGBA_8888)return nullptr;
    ncnn::Mat input=ncnn::Mat::from_android_bitmap(env,bitmap,ncnn::Mat::PIXEL_RGBA2RGB);if(input.empty())return nullptr;
    const float norm[3]={1.f/255.f,1.f/255.f,1.f/255.f};input.substract_mean_normalize(nullptr,norm);
    ncnn::Extractor ex=g_net->create_extractor();ex.input("in0",input);ncnn::Mat output;
    if(ex.extract("out0",output)!=0)return nullptr;
    if((int)(output.w*output.h*output.c)!=CHANNELS*ANCHORS)return nullptr;
    ncnn::Mat flat=output.reshape(ANCHORS,CHANNELS);std::vector<float> values((size_t)CHANNELS*ANCHORS);
    for(int row=0;row<CHANNELS;row++)std::memcpy(values.data()+(size_t)row*ANCHORS,flat.row(row),ANCHORS*sizeof(float));
    jfloatArray result=env->NewFloatArray(CHANNELS*ANCHORS);if(result)env->SetFloatArrayRegion(result,0,CHANNELS*ANCHORS,values.data());return result;
}
extern "C" JNIEXPORT void JNICALL
Java_com_blackman_adai_YoloNative_nativeRelease(JNIEnv*,jclass){releaseEngine();ncnn::destroy_gpu_instance();}
