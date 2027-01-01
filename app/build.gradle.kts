plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val coreDir = rootProject.layout.projectDirectory.dir("core")
val coreVersion =
    providers
        .fileContents(coreDir.file("Cargo.toml"))
        .asText
        .get()
        .lineSequence()
        .first { it.startsWith("version = ") }
        .substringAfter('"')
        .substringBefore('"')
val nativeTarget = "aarch64-unknown-linux-musl"
val nativeDir = layout.buildDirectory.dir("generated/eclipse/jniLibs")
val compileCore =
    tasks.register<Exec>("compileCore") {
        workingDir(coreDir)
        val cargo = providers.environmentVariable("CARGO").orNull ?: "cargo"
        commandLine(
            cargo,
            "build",
            "--locked",
            "--release",
            "--target",
            nativeTarget,
            "--target-dir",
            "target",
        )
        if (gradle.startParameter.isOffline) args("--offline")
    }
val stageCore =
    tasks.register<Sync>("stageCore") {
        dependsOn(compileCore)
        from(coreDir.file("target/$nativeTarget/release/eclipse")) {
            into("arm64-v8a")
            rename { "libeclipse.so" }
        }
        into(nativeDir)
    }

tasks.named("preBuild") { dependsOn(stageCore) }

val localSigning = providers.gradleProperty("eclipseLocalSigning").orNull == "true"
val releaseStore = providers.environmentVariable("ECLIPSE_KEYSTORE").orNull

require(!localSigning || releaseStore == null) { "请选择一种签名方式" }

android {
    sourceSets.getByName("main").jniLibs.directories.apply {
        clear()
        add(nativeDir.get().asFile.absolutePath)
    }
    if (releaseStore != null) {
        signingConfigs.create("publish") {
            storeFile = file(releaseStore)
            storePassword = providers.environmentVariable("ECLIPSE_STORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("ECLIPSE_KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("ECLIPSE_KEY_PASSWORD").get()
        }
    }
    namespace = "com.t0x5.thermal"
    buildToolsVersion = "37.0.0"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "com.t0x5.thermal"
        minSdk = 29
        targetSdk = 37
        versionCode = 261255
        versionName = "v$coreVersion"
    }

    buildTypes {
        release {
            signingConfig =
                when {
                    localSigning -> signingConfigs.getByName("debug")
                    releaseStore != null -> signingConfigs.getByName("publish")
                    else -> null
                }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs.useLegacyPackaging = true
        jniLibs.keepDebugSymbols += "**/libeclipse.so"
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
    }
}

kotlin {
    jvmToolchain(25)
    compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21 }
}

dependencies {
    implementation("top.yukonga.miuix.kmp:miuix-nav-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc06")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.foundation:foundation:1.13.0")
    compileOnly(files("libs/xposed-api-82.jar"))
}
