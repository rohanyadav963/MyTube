# Media3
-keepattributes *Annotation*
-keepclassmembers class androidx.media3.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# NewPipeExtractor & transitive libraries (Rhino, Jsoup, nanojson, protobuf-javalite)
-keep class org.schabi.newpipe.** { *; }
-dontwarn org.schabi.newpipe.**

-keep class com.grack.nanojson.** { *; }

-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-dontwarn javax.script.**
-dontwarn java.beans.**

-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

-keep class com.google.protobuf.** { *; }
-dontwarn com.google.protobuf.**

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature
-keepattributes Exceptions
