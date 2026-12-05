# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.taskflow.app.**$$serializer { *; }
-keepclassmembers class com.taskflow.app.** { *** Companion; }
-keepclasseswithmembers class com.taskflow.app.** { kotlinx.serialization.KSerializer serializer(...); }
