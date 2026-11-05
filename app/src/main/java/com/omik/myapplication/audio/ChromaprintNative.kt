package com.omik.myapplication.audio

/** Thin JNI wrapper around the official Chromaprint C API. */
internal object ChromaprintNative {
    init {
        System.loadLibrary("chromaprint")
        System.loadLibrary("kintana_chromaprint")
    }

    @JvmStatic
    external fun nativeCreate(sampleRate: Int, channels: Int): Long

    @JvmStatic
    external fun nativeFeed(context: Long, samples: ShortArray, sampleCount: Int): Boolean

    @JvmStatic
    external fun nativeFinish(context: Long): Boolean

    @JvmStatic
    external fun nativeGetFingerprint(context: Long): String?

    @JvmStatic
    external fun nativeFree(context: Long)
}
