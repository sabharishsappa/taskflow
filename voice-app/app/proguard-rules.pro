# sherpa-onnx is called from native code through JNI: keep its classes and fields as they are.
-keep class com.k2fsa.sherpa.onnx.** { *; }
# Optional compression codecs commons-compress can use but we never need.
-dontwarn org.apache.commons.compress.**
-dontwarn org.brotli.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.tukaani.xz.**
-dontwarn org.objectweb.asm.**
