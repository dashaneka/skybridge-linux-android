# R8 optimization rules for rjnish v2.0.0
-repackageclasses 'r'
-allowaccessmodification

# Keep Android entry points & FileProvider
-keep public class lol.bestai.rjnish.MainActivity
-keep public class lol.bestai.rjnish.AgentMonitorService
-keep public class lol.bestai.rjnish.ui.UsageAlarm
-keep public class lol.bestai.rjnish.widgets.HomeWidget
-keep public class lol.bestai.rjnish.widgets.WidgetStudio
-keep public class lol.bestai.rjnish.widgets.WidgetSync
-keep public class androidx.core.content.FileProvider { *; }

# Keep OkHttp / Kotlin coroutines internals safely
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Strip verbose debug logs in release
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
-keep class lol.bestai.rjnish.ui.PhoneSaveWorker { public <init>(...); }

# Room derives this name from WorkDatabase and invokes the constructor by reflection.
# Keeping only the class name lets full-mode R8 remove the constructor.
-keep class androidx.work.impl.WorkDatabase
-keep class androidx.work.impl.WorkDatabase_Impl { public <init>(); }
-keep class lol.bestai.rjnish.RjnishApplication { public <init>(); }
