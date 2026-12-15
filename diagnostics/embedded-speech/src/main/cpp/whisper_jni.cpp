#include "jni_text.h"
#include "whisper.h"
#include <android/asset_manager_jni.h>
#include <memory>
#include <string>
#include <vector>

namespace {
struct AssetLoader {
    AAsset *asset;
    bool exhausted = false;
};

size_t read_model(void *opaque, void *output, size_t size) {
    auto &loader = *static_cast<AssetLoader *>(opaque);
    auto *bytes = static_cast<unsigned char *>(output);
    size_t total = 0;
    while (total < size) {
        const int count = AAsset_read(loader.asset, bytes + total, size - total);
        if (count <= 0) {
            loader.exhausted = true;
            break;
        }
        total += count;
    }
    return total;
}

bool model_eof(void *opaque) {
    auto &loader = *static_cast<AssetLoader *>(opaque);
    return loader.exhausted || AAsset_getRemainingLength64(loader.asset) == 0;
}

struct AbortState {
    JavaVM *vm;
    jobject control;
    jmethodID cancelled;
    jmethodID expired;
};

bool should_abort(void *opaque) {
    auto &state = *static_cast<AbortState *>(opaque);
    JNIEnv *env = nullptr;
    const auto status = state.vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6);
    if (status == JNI_EDETACHED && state.vm->AttachCurrentThread(&env, nullptr) != JNI_OK) return true;
    if (!env) return true;
    const bool abort = env->CallBooleanMethod(state.control, state.cancelled)
                       || env->CallBooleanMethod(state.control, state.expired);
    if (status == JNI_EDETACHED) state.vm->DetachCurrentThread();
    return abort;
}
} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_jancoo_hebrewlearning_asr_WhisperBackend_open(JNIEnv *env, jclass, jobject assets) {
    auto *manager = AAssetManager_fromJava(env, assets);
    if (!manager) return 0;
    std::unique_ptr<AAsset, decltype(&AAsset_close)> asset(
            AAssetManager_open(manager, "models/whisper/model.bin", AASSET_MODE_STREAMING),
            AAsset_close);
    if (!asset) return 0;
    AssetLoader source{asset.get()};
    whisper_model_loader loader{
        &source, read_model, model_eof, [](void *) {}
    };
    auto params = whisper_context_default_params();
    params.use_gpu = false;
    try {
        return reinterpret_cast<jlong>(whisper_init_with_params(&loader, params));
    } catch (const std::exception &) {
        return 0;
    }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_jancoo_hebrewlearning_asr_WhisperBackend_decode(
        JNIEnv *env, jclass, jlong handle, jshortArray samples, jint count, jobject control) {
    std::vector<jshort> pcm(count);
    env->GetShortArrayRegion(samples, 0, count, pcm.data());
    if (env->ExceptionCheck()) return nullptr;
    std::vector<float> waveform;
    waveform.reserve(count);
    for (const auto sample : pcm) waveform.push_back(sample / 32768.0f);

    auto type = env->GetObjectClass(control);
    AbortState abort{};
    env->GetJavaVM(&abort.vm);
    abort.cancelled = env->GetMethodID(type, "cancelled", "()Z");
    abort.expired = env->GetMethodID(type, "expired", "()Z");
    if (!abort.cancelled || !abort.expired) return nullptr;
    abort.control = env->NewGlobalRef(control);
    if (!abort.control) return nullptr;

    auto params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.language = "he";
    params.detect_language = false;
    params.translate = false;
    params.no_context = true;
    params.no_timestamps = true;
    params.print_special = false;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.n_threads = 4;
    params.audio_ctx = 512; // 10.24 seconds of encoder context for up to 8 seconds of PCM.
    params.temperature_inc = 0.0f;
    params.abort_callback = should_abort;
    params.abort_callback_user_data = &abort;

    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    int code = -1;
    try {
        code = whisper_full(ctx, params, waveform.data(), count);
    } catch (const std::exception &) {
        // Java maps the failed attempt to RETRY.
    }
    env->DeleteGlobalRef(abort.control);
    if (code != 0) return nullptr;
    std::string text;
    for (int i = 0; i < whisper_full_n_segments(ctx); ++i) {
        text += whisper_full_get_segment_text(ctx, i);
    }
    return utf8_bytes(env, text.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_jancoo_hebrewlearning_asr_WhisperBackend_free(JNIEnv *, jclass, jlong handle) {
    whisper_free(reinterpret_cast<whisper_context *>(handle));
}
