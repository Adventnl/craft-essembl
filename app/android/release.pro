-keep,allowoptimization class com.fittingroom.android.MainActivity { public <init>(); }
-keep,allowoptimization class com.fittingroom.android.CaptureProvider { public <init>(); }
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
