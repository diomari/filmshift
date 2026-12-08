# kotlinx.serialization keeps generated serializers reachable by reflection.
# Project/Clip/LookSettings and the LUT index all round-trip through these, so
# stripping them turns every saved project into a parse failure at launch.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class tech.filmshift.filmshift.** {
    *** Companion;
}
-keepclasseswithmembers class tech.filmshift.filmshift.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# The @Serializable data classes themselves, and their generated $$serializer.
-keep @kotlinx.serialization.Serializable class tech.filmshift.filmshift.** { *; }
-keepclassmembers class tech.filmshift.filmshift.** {
    public static ** INSTANCE;
}

# Media3 resolves effect, codec and video-graph classes reflectively in places —
# DefaultVideoFrameProcessor.Factory is constructed by name from playback.
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
