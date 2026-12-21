# Preserve diagnostic logging in release builds. No log stripping rules.


# Retain the original SDK provider parcel identity.
-keepnames class moe.shizuku.api.BinderContainer
-keepclassmembers class moe.shizuku.api.BinderContainer {
   public static final android.os.Parcelable$Creator CREATOR;
}

# Keep our optional SDK extensions available inside the release app.
-keep class rikka.shizuku.ShizukuDelegation { *; }
-keep class rikka.shizuku.ShizukuGames { *; }
-keep class rikka.shizuku.ShizukuGames$* { *; }
-keep class rikka.shizuku.GameApiProtocol { *; }
