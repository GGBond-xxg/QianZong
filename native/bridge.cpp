#include <jni.h>
#include <cstdint>
#include <cstddef>
extern "C" int64_t qz_parse(const uint8_t*, size_t, uint32_t);
extern "C" int64_t qz_convert(int64_t, uint32_t, uint32_t, int64_t);
extern "C" int64_t qz_sum(const int64_t*, size_t);
extern "C" JNIEXPORT jlong JNICALL Java_com_qianzong_app_data_NativeCore_parse(JNIEnv* e,jobject,jstring s,jint scale) {
    if (!s) return -1;
    const char* p=e->GetStringUTFChars(s,nullptr); if(!p) return -1;
    auto result=qz_parse(reinterpret_cast<const uint8_t*>(p),e->GetStringUTFLength(s),scale);
    e->ReleaseStringUTFChars(s,p); return result;
}
extern "C" JNIEXPORT jlong JNICALL Java_com_qianzong_app_data_NativeCore_convert(JNIEnv*,jobject,jlong a,jint f,jint t,jlong r) {return qz_convert(a,f,t,r);}
extern "C" JNIEXPORT jlong JNICALL Java_com_qianzong_app_data_NativeCore_sum(JNIEnv* e,jobject,jlongArray a) {
    auto n=e->GetArrayLength(a); if(!n) return 0;
    auto p=e->GetLongArrayElements(a,nullptr); if(!p) return INT64_MIN;
    auto result=qz_sum(reinterpret_cast<const int64_t*>(p),n); e->ReleaseLongArrayElements(a,p,JNI_ABORT); return result;
}
