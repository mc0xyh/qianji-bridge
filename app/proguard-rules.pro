# kotlinx-serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.mc0xy.qianjibridge.**$$serializer { *; }
-keepclassmembers class com.mc0xy.qianjibridge.** { *** Companion; }
-keepclasseswithmembers class com.mc0xy.qianjibridge.** { kotlinx.serialization.KSerializer serializer(...); }
