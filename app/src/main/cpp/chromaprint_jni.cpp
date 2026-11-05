#include <jni.h>

#include <cstdint>
#include <limits>
#include <new>

#include <chromaprint.h>

namespace {

struct FingerprintContext {
    ChromaprintContext* chromaprint = nullptr;
    bool finished = false;
};

static_assert(sizeof(FingerprintContext*) <= sizeof(jlong),
              "A native context pointer must fit in a JNI long");

FingerprintContext* from_handle(jlong handle) {
    return reinterpret_cast<FingerprintContext*>(static_cast<uintptr_t>(handle));
}

jlong to_handle(FingerprintContext* context) {
    return static_cast<jlong>(reinterpret_cast<uintptr_t>(context));
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_omik_myapplication_audio_ChromaprintNative_nativeCreate(
        JNIEnv*, jclass, jint sample_rate, jint channels) {
    if (sample_rate <= 0 || channels <= 0) {
        return 0;
    }

    auto* context = new (std::nothrow) FingerprintContext();
    if (context == nullptr) {
        return 0;
    }

    context->chromaprint = chromaprint_new(CHROMAPRINT_ALGORITHM_DEFAULT);
    if (context->chromaprint == nullptr ||
        !chromaprint_start(context->chromaprint, sample_rate, channels)) {
        if (context->chromaprint != nullptr) {
            chromaprint_free(context->chromaprint);
        }
        delete context;
        return 0;
    }

    return to_handle(context);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_omik_myapplication_audio_ChromaprintNative_nativeFeed(
        JNIEnv* env, jclass, jlong handle, jshortArray samples, jint length) {
    FingerprintContext* context = from_handle(handle);
    if (context == nullptr || context->chromaprint == nullptr || context->finished ||
        samples == nullptr || length < 0 ||
        length > env->GetArrayLength(samples) ||
        length > std::numeric_limits<int>::max()) {
        return JNI_FALSE;
    }
    if (length == 0) {
        return JNI_TRUE;
    }

    jboolean is_copy = JNI_FALSE;
    jshort* data = env->GetShortArrayElements(samples, &is_copy);
    if (data == nullptr) {
        return JNI_FALSE;
    }

    const int ok = chromaprint_feed(
            context->chromaprint,
            reinterpret_cast<const int16_t*>(data),
            static_cast<int>(length));
    // PCM is read-only from Chromaprint's perspective: never copy back changes.
    env->ReleaseShortArrayElements(samples, data, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_omik_myapplication_audio_ChromaprintNative_nativeFinish(
        JNIEnv*, jclass, jlong handle) {
    FingerprintContext* context = from_handle(handle);
    if (context == nullptr || context->chromaprint == nullptr || context->finished) {
        return JNI_FALSE;
    }

    if (!chromaprint_finish(context->chromaprint)) {
        return JNI_FALSE;
    }
    context->finished = true;
    return JNI_TRUE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_omik_myapplication_audio_ChromaprintNative_nativeGetFingerprint(
        JNIEnv* env, jclass, jlong handle) {
    FingerprintContext* context = from_handle(handle);
    if (context == nullptr || context->chromaprint == nullptr || !context->finished) {
        return nullptr;
    }

    char* fingerprint = nullptr;
    if (!chromaprint_get_fingerprint(context->chromaprint, &fingerprint) ||
        fingerprint == nullptr) {
        if (fingerprint != nullptr) {
            chromaprint_dealloc(fingerprint);
        }
        return nullptr;
    }

    // Fingerprints are ASCII, which is valid JNI modified UTF-8.
    jstring result = env->NewStringUTF(fingerprint);
    chromaprint_dealloc(fingerprint);
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_omik_myapplication_audio_ChromaprintNative_nativeFree(
        JNIEnv*, jclass, jlong handle) {
    FingerprintContext* context = from_handle(handle);
    if (context == nullptr) {
        return;
    }
    if (context->chromaprint != nullptr) {
        chromaprint_free(context->chromaprint);
    }
    delete context;
}
