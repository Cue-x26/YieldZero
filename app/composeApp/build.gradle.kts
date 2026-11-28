import java.net.URI
import java.nio.file.FileSystems
import java.nio.file.Files

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.sqldelight)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val desktopMain by getting

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material)
            implementation(compose.ui)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.sqldelight.coroutines)
            implementation(libs.sqldelight.primitive.adapters)
            implementation(libs.zxing.core)
            implementation(libs.bouncycastle.bcprov)
        }

        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.sqldelight.android.driver)
        }

        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.sqldelight.sqlite.driver)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

android {
    namespace = "com.yieldzero.design.preview"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.yieldzero.design.preview"
        minSdk = 26
        targetSdk = 36
        versionCode = 18
        versionName = "0.7.1-notifications"
    }

    signingConfigs {
        getByName("debug") {
            // Uses standard ~/.android/debug.keystore
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "org/bouncycastle/pqc/**",
                "org/bouncycastle/x509/**",
                "DebugProbesKt.bin",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            )
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

compose.desktop {
    application {
        mainClass = "com.yieldzero.prototype.gatea.MainKt"
        jvmArgs += listOf(
            "-Xms32m",
            "-Xmx256m",
            "-XX:+UseSerialGC",
            "-XX:MaxHeapFreeRatio=30",
            "-XX:MinHeapFreeRatio=15"
        )

        buildTypes.release.proguard {
            isEnabled.set(true)
            obfuscate.set(false)
            optimize.set(true)
            configurationFiles.from(project.file("compose-desktop-proguard.pro"))
        }

        nativeDistributions {
            targetFormats(org.jetbrains.compose.desktop.application.dsl.TargetFormat.AppImage)
            packageName = "yieldzero"
            packageVersion = "0.6.0"
            description = "YieldZero — AMOLED Local-First Productivity"
            vendor = "YieldZero"
            modules("java.instrument", "java.naming", "java.sql", "jdk.unsupported")
        }
    }
}

tasks.matching {
    it.name == "packageUberJarForCurrentOS" ||
        it.name == "packageReleaseUberJarForCurrentOS" ||
        it.name == "proguardReleaseJars" ||
        it.name == "createReleaseDistributable"
}.configureEach {
    doLast {
        val jarDirs = listOf(
            file("${layout.buildDirectory.get().asFile}/compose/jars"),
            file("${layout.buildDirectory.get().asFile}/compose/tmp/main-release/jars"),
            file("${layout.buildDirectory.get().asFile}/compose/tmp/main-release/proguard"),
            file("${layout.buildDirectory.get().asFile}/compose/binaries/main-release/app/yieldzero/lib/app")
        )
        for (jarDir in jarDirs) {
            if (!jarDir.exists()) continue
            jarDir.listFiles { _, name -> name.endsWith(".jar") }?.forEach { jar ->
                try {
                    val zipUri = URI.create("jar:" + jar.toURI())
                    FileSystems.newFileSystem(zipUri, emptyMap<String, Any>()).use { fs ->
                        val metaInf = fs.getPath("/META-INF")
                        if (Files.exists(metaInf)) {
                            Files.list(metaInf).use { stream ->
                                val toDelete = stream.filter { p ->
                                    val n = p.fileName.toString().uppercase()
                                    n.endsWith(".SF") || n.endsWith(".DSA") || n.endsWith(".RSA")
                                }.toList()
                                for (p in toDelete) {
                                    Files.deleteIfExists(p)
                                }
                            }
                        }

                        // Strip non-Linux-x64 SQLite JNI natives & unused BouncyCastle PQC/x509 bundles
                        val nativeRoot = fs.getPath("/org/sqlite/native")
                        if (Files.exists(nativeRoot)) {
                            Files.walk(nativeRoot).use { stream ->
                                val paths = stream.sorted(Comparator.reverseOrder()).toList()
                                for (p in paths) {
                                    val s = p.toString()
                                    val keep = s == "/org/sqlite/native" ||
                                        s == "/org/sqlite/native/Linux" ||
                                        s.startsWith("/org/sqlite/native/Linux/x86_64")
                                    if (!keep) Files.deleteIfExists(p)
                                }
                            }
                        }

                        for (deadDir in listOf("/org/bouncycastle/pqc", "/org/bouncycastle/x509")) {
                            val dirPath = fs.getPath(deadDir)
                            if (Files.exists(dirPath)) {
                                Files.walk(dirPath).use { stream ->
                                    stream.sorted(Comparator.reverseOrder()).forEach { p ->
                                        Files.deleteIfExists(p)
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }
}

sqldelight {
    databases {
        create("AppDatabase") {
            packageName.set("com.yieldzero.prototype.gatea.db")
        }
    }
}

composeCompiler {
    reportsDestination = layout.buildDirectory.dir("compose_compiler")
    metricsDestination = layout.buildDirectory.dir("compose_compiler")
}
