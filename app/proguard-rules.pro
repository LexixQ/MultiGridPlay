# MultiGridPlay R8 / ProGuard keep rules (#54)

# Keep XML-inflated custom views and constructors
-keep class dev.lexix.multigridplay.ui.VideoSlotView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Keep Manifest-registered components explicitly
-keep class dev.lexix.multigridplay.ui.MainActivity { *; }
-keep class dev.lexix.multigridplay.player.BackgroundAudioService { *; }

# Preserve enum valueOf() used by session & backup serialization codecs
-keepclassmembers enum dev.lexix.multigridplay.model.* {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Media3 / ExoPlayer / Transformer / Effect reflection safety
-dontwarn androidx.media3.**
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.transformer.** { *; }
-keep class androidx.media3.effect.** { *; }
-keep class androidx.media3.ui.** { *; }

# Jetpack WindowManager foldable extensions
-dontwarn androidx.window.**
