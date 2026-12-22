# Keep Android entry points referenced by AndroidManifest.xml
-keep public class com.local.truevibe.TrueVibeApplication { *; }
-keep public class com.local.truevibe.VibrateTileService { *; }
-keep public class com.local.truevibe.RingerToggleService { *; }
-keep public class com.local.truevibe.SettingsActivity { *; }

# Keep Material Components XML views inflated via reflection if referenced dynamically
-keepclassmembers class * extends android.view.View {
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
