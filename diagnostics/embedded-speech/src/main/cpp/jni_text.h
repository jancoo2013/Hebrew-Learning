#pragma once

#include <jni.h>
#include <cstring>

inline jbyteArray utf8_bytes(JNIEnv *env, const char *text) {
    if (!text) return nullptr;
    const auto size = static_cast<jsize>(std::strlen(text));
    auto bytes = env->NewByteArray(size);
    if (bytes) env->SetByteArrayRegion(bytes, 0, size, reinterpret_cast<const jbyte *>(text));
    return bytes;
}
