# Keep native bridges and Go-generated bindings used by libv2ray.
-keep class libv2ray.** { *; }
-keep class go.** { *; }

# Keep Android components referenced by the manifest and reflection.
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.app.Activity
