import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

// Kredensial keystore release disimpan di luar repo (~/.hihu-keys/keystore.properties)
// supaya tidak pernah ikut ter-push ke repositori publik.
val keystorePropsFile = File(System.getProperty("user.home") ?: ".", ".hihu-keys/keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) keystorePropsFile.inputStream().use { load(it) }
}
val releaseStoreFile = keystoreProps.getProperty("storeFile")?.let { File(it) }
val hasReleaseKey = releaseStoreFile?.isFile == true

// Token bridge & sidik sertifikat bisa di-override lewat ~/.gradle/gradle.properties.
val bridgeKeyValue: String = providers.gradleProperty("hihu.bridgeKey").getOrElse("")
val signerSha256Value: String = providers.gradleProperty("hihu.signerSha256")
    .getOrElse("AAB63AB5D9E4C0C3CFFA3192F3A8250E18B05B36B3496537CC0EC523C9F9FEE7")

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.local.hihuagent"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.local.hihuagent"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        resourceConfigurations += listOf("in", "en")

        // Nilai sensitif tidak ditulis di sumber publik: diambil dari gradle property.
        buildConfigField("String", "DEFAULT_BRIDGE_KEY", "\"$bridgeKeyValue\"")
        buildConfigField("String", "EXPECTED_SIGNER_SHA256", "\"$signerSha256Value\"")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            isJniDebuggable = false
            isPseudoLocalesEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseKey) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/INDEX.LIST",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.okhttp)
    implementation(libs.okhttp.sse)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
}

/** Nama arsip keluaran Gradle: HiHu-Agent-debug.apk / HiHu-Agent-release.apk. */
base {
    archivesName.set("HiHu-Agent")
}

/**
 * Salinan bernama persis "HiHu-Agent.apk" tepat setelah assembleDebug selesai,
 * supaya file yang dibagikan tidak lagi berakhiran "-debug".
 */
tasks.register<Copy>("copyDebugApkAsHiHuAgent") {
    dependsOn("assembleDebug")
    from(layout.buildDirectory.dir("outputs/apk/debug")) {
        include("HiHu-Agent-debug.apk")
        rename { "HiHu-Agent.apk" }
    }
    into(layout.buildDirectory.dir("outputs/hihu"))
}
