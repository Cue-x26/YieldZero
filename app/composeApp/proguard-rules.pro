# YieldZero Android Release R8 Rules

# Keep readable line numbers and source names for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute YieldZero

# BouncyCastle lightweight primitives (direct crypto calls in SyncCrypto, no JCE provider lookup)
-dontwarn org.bouncycastle.**
-keep class org.bouncycastle.crypto.CryptoServicesRegistrar { *; }

# ZXing QR generator & scanner
-dontwarn com.google.zxing.**
-keep class com.google.zxing.DecodeHintType { *; }
-keep class com.google.zxing.EncodeHintType { *; }

# Coroutines & SQLDelight
-dontwarn kotlinx.coroutines.debug.**
-dontwarn okio.**
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler

# Keep Android app entrypoints & platform interop classes explicitly
-keep class com.yieldzero.design.preview.MainActivity { *; }
-keep class com.yieldzero.prototype.notification.** { *; }
-keep class androidx.core.app.NotificationCompat$ProgressStyle { *; }
-keep class androidx.core.app.NotificationCompat$ProgressStyle$* { *; }
-keep class com.yieldzero.prototype.sync.crypto.PlatformIdentityStorage { *; }
