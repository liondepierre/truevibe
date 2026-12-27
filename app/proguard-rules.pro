# Manifest entry points (TrueVibeApplication, VibrateTileService, RingerToggleService,
# SettingsActivity) and XML-inflated views are already kept by AAPT2-generated rules.
# Keeping rules minimal lets R8 full mode shrink, inline, and optimize internal members.

-keepclassmembers class * extends android.view.View {
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Strip verbose/debug/info logs from release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
