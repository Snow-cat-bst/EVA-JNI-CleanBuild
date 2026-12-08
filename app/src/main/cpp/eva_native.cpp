#include <jni.h>
#include <string>

extern "C"
JNIEXPORT jstring JNICALL
Java_com_eva_companion_MainActivity_nativeGetStatus(
        JNIEnv* env,
        jobject /* thiz */) {

    std::string status =
        "E-VA Native Core Ready";

    return env->NewStringUTF(status.c_str());
}
