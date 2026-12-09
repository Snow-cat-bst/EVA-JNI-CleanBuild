#include <jni.h>
#include <string>
#include <mutex>

#include "llama.h"

namespace {

std::mutex g_mutex;

llama_model * g_model = nullptr;
llama_context * g_ctx = nullptr;

bool g_backend_initialized = false;
std::string g_chat_template;

void unload_model_locked() {
    if (g_ctx != nullptr) {
        llama_free(g_ctx);
        g_ctx = nullptr;
    }

    if (g_model != nullptr) {
        llama_model_free(g_model);
        g_model = nullptr;
    }

    g_chat_template.clear();
}

jstring make_result(JNIEnv * env, const std::string & value) {
    return env->NewStringUTF(value.c_str());
}

}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_eva_companion_MainActivity_nativeGetStatus(
        JNIEnv * env,
        jobject /* thiz */) {

    std::lock_guard<std::mutex> lock(g_mutex);

    if (g_model != nullptr && g_ctx != nullptr) {
        return make_result(env, "Qwen GGUF Model Loaded");
    }

    return make_result(env, "E-VA Native Core Ready - Model Not Loaded");
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_eva_companion_MainActivity_nativeLoadModel(
        JNIEnv * env,
        jobject /* thiz */,
        jstring model_path) {

    if (model_path == nullptr) {
        return make_result(env, "ERROR: Model path is empty");
    }

    const char * path = env->GetStringUTFChars(model_path, nullptr);

    if (path == nullptr) {
        return make_result(env, "ERROR: Cannot read model path");
    }

    std::lock_guard<std::mutex> lock(g_mutex);

    unload_model_locked();

    if (!g_backend_initialized) {
        llama_backend_init();
        g_backend_initialized = true;
    }

    llama_model_params model_params =
            llama_model_default_params();

    model_params.n_gpu_layers = 0;

    g_model = llama_model_load_from_file(
            path,
            model_params
    );

    env->ReleaseStringUTFChars(model_path, path);

    if (g_model == nullptr) {
        return make_result(env, "ERROR: GGUF model loading failed");
    }

    llama_context_params ctx_params =
            llama_context_default_params();

    ctx_params.n_ctx = 2048;
    ctx_params.n_batch = 256;
    ctx_params.n_ubatch = 128;
    ctx_params.n_seq_max = 1;
    ctx_params.n_threads = 4;
    ctx_params.n_threads_batch = 4;
    ctx_params.embeddings = false;
    ctx_params.offload_kqv = false;

    g_ctx = llama_init_from_model(
            g_model,
            ctx_params
    );

    if (g_ctx == nullptr) {
        unload_model_locked();

        return make_result(
                env,
                "ERROR: Context initialization failed"
        );
    }

    const char * chat_template =
            llama_model_chat_template(g_model, nullptr);

    if (chat_template != nullptr) {
        g_chat_template = chat_template;
    }

    return make_result(
            env,
            "SUCCESS: GGUF model and Context loaded"
    );
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_eva_companion_MainActivity_nativeGetChatTemplate(
        JNIEnv * env,
        jobject /* thiz */) {

    std::lock_guard<std::mutex> lock(g_mutex);

    if (g_model == nullptr || g_chat_template.empty()) {
        return make_result(env, "ERROR: Chat template unavailable");
    }

    return make_result(env, g_chat_template);
}

extern "C"
JNIEXPORT void JNICALL
Java_com_eva_companion_MainActivity_nativeUnloadModel(
        JNIEnv * /* env */,
        jobject /* thiz */) {

    std::lock_guard<std::mutex> lock(g_mutex);

    unload_model_locked();
}
