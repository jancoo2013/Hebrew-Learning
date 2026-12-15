#include "jni_text.h"
#include "sherpa-onnx/c-api/c-api.h"
#include <array>
#include <exception>
#include <string>

namespace {
using Recognizer = const SherpaOnnxOnlineRecognizer;
using Stream = const SherpaOnnxOnlineStream;

void decode_ready(Recognizer *recognizer, Stream *stream) {
    while (SherpaOnnxIsOnlineStreamReady(recognizer, stream)) {
        SherpaOnnxDecodeOnlineStream(recognizer, stream);
    }
}
} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_jancoo_hebrewlearning_asr_ZipformerBackend_open(JNIEnv *env, jclass, jstring root) {
    const char *utf = env->GetStringUTFChars(root, nullptr);
    if (!utf) return 0;
    const std::string dir(utf);
    env->ReleaseStringUTFChars(root, utf);
    auto encoder = dir + "/encoder.int8.onnx";
    auto decoder = dir + "/decoder.int8.onnx";
    auto joiner = dir + "/joiner.int8.onnx";
    auto tokens = dir + "/tokens.txt";
    SherpaOnnxOnlineRecognizerConfig config{};
    config.feat_config = {16000, 80};
    config.model_config.transducer = {encoder.c_str(), decoder.c_str(), joiner.c_str()};
    config.model_config.tokens = tokens.c_str();
    config.model_config.num_threads = 2;
    config.model_config.provider = "cpu";
    config.model_config.model_type = "zipformer2";
    config.decoding_method = "greedy_search";
    config.max_active_paths = 4;
    try {
        return reinterpret_cast<jlong>(SherpaOnnxCreateOnlineRecognizer(&config));
    } catch (const std::exception &) {
        return 0;
    }
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_jancoo_hebrewlearning_asr_ZipformerBackend_newStream(JNIEnv *, jclass, jlong model) {
    try {
        return reinterpret_cast<jlong>(SherpaOnnxCreateOnlineStream(reinterpret_cast<Recognizer *>(model)));
    } catch (const std::exception &) {
        return 0;
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_jancoo_hebrewlearning_asr_ZipformerBackend_feed(
        JNIEnv *env, jclass, jlong model, jlong stream, jshortArray samples, jint count) {
    std::array<jshort, 320> pcm{};
    std::array<float, 320> waveform{};
    if (count < 0 || count > static_cast<jint>(pcm.size())) return JNI_FALSE;
    env->GetShortArrayRegion(samples, 0, count, pcm.data());
    if (env->ExceptionCheck()) return JNI_FALSE;
    for (int i = 0; i < count; ++i) waveform[i] = pcm[i] / 32768.0f;
    auto *recognizer = reinterpret_cast<Recognizer *>(model);
    auto *utterance = reinterpret_cast<Stream *>(stream);
    try {
        SherpaOnnxOnlineStreamAcceptWaveform(utterance, 16000, waveform.data(), count);
        decode_ready(recognizer, utterance);
        return JNI_TRUE;
    } catch (const std::exception &) {
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_jancoo_hebrewlearning_asr_ZipformerBackend_finishStream(
        JNIEnv *env, jclass, jlong model, jlong stream) {
    auto *recognizer = reinterpret_cast<Recognizer *>(model);
    auto *utterance = reinterpret_cast<Stream *>(stream);
    try {
        // Supply right context after the last real frame, as in sherpa-onnx streaming examples.
        const std::array<float, 24000> tail{};
        SherpaOnnxOnlineStreamAcceptWaveform(utterance, 16000, tail.data(), tail.size());
        SherpaOnnxOnlineStreamInputFinished(utterance);
        decode_ready(recognizer, utterance);
        auto *result = SherpaOnnxGetOnlineStreamResult(recognizer, utterance);
        if (!result) return nullptr;
        auto text = utf8_bytes(env, result->text);
        SherpaOnnxDestroyOnlineRecognizerResult(result);
        return text;
    } catch (const std::exception &) {
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_jancoo_hebrewlearning_asr_ZipformerBackend_freeStream(JNIEnv *, jclass, jlong stream) {
    SherpaOnnxDestroyOnlineStream(reinterpret_cast<Stream *>(stream));
}

extern "C" JNIEXPORT void JNICALL
Java_com_jancoo_hebrewlearning_asr_ZipformerBackend_free(JNIEnv *, jclass, jlong model) {
    SherpaOnnxDestroyOnlineRecognizer(reinterpret_cast<Recognizer *>(model));
}
