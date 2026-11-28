# Compose Desktop Release ProGuard Rules (obfuscate = false)

-ignorewarnings
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# App Entrypoint
-keep public class com.yieldzero.prototype.gatea.MainKt {
    public static void main(java.lang.String[]);
}

# SQLite JDBC & Native JNI callbacks (libsqlitejdbc.so)
-keep class org.sqlite.JDBC { *; }
-keep class org.sqlite.SQLiteConfig { *; }
-keep class org.sqlite.SQLiteConfig$** { *; }
-keep class org.sqlite.core.** { *; }
-keep class org.sqlite.Function { *; }
-keep class org.sqlite.Function$** { *; }
-keep class org.sqlite.ProgressHandler { *; }
-keep class org.sqlite.BusyHandler { *; }
-keep class org.sqlite.Collation { *; }
-keep class org.sqlite.date.** { *; }

# SQLDelight Drivers & Adapters
-keep class app.cash.sqldelight.** { *; }

# Kotlin Coroutines ServiceLoader & FastServiceLoader
-keep class * implements kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class * implements kotlinx.coroutines.CoroutineExceptionHandler { *; }
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# BouncyCastle lightweight direct primitives used by SyncCrypto
-keep class org.bouncycastle.crypto.params.** { *; }
-keep class org.bouncycastle.crypto.CryptoServicesRegistrar { *; }

# ZXing QRCode Writer/Reader
-keep class com.google.zxing.qrcode.** { *; }

# Compose Desktop & Skiko JNI bindings
-keep class org.jetbrains.skia.** { *; }
-keep class org.jetbrains.skiko.** { *; }
-keep class androidx.compose.ui.platform.** { *; }
-keepclassmembers class * {
    native <methods>;
}
