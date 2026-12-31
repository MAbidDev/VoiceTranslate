# Keep JNI bridge methods called from native C code
-keep class com.voicetranslate.app.asr.TinyAsrBridge {
    native <methods>;
}
