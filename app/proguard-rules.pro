# Minimalist Launcher ProGuard / R8 rules
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Keep Android entry points & system services invoked by the framework
-keep class com.personal.minimalistlauncher.MinimalistApp { *; }
-keep class com.personal.minimalistlauncher.ui.MainActivity { *; }
-keep class com.personal.minimalistlauncher.ui.InterventionActivity { *; }
-keep class com.personal.minimalistlauncher.service.** { *; }

# Keep Android StatusBarManager reflection call used by swipe-down shade
-keepclassmembers class android.app.StatusBarManager {
    public void expandNotificationsPanel();
}
