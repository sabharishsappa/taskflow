# sherpa-onnx is called from native code through JNI: keep its classes and fields as they are.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# The on-device language model library is called from native code too.
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.**
