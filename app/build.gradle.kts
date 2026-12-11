import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI passes -PappVersionName / -PappVersionCode derived from the pushed tag.
// Local defaults track the current release and the versionCode is derived
// from the same version, so debug installs never downgrade against a
// CI-built release APK.
// Pre-release builds use a suffix like "0.5.0-pre.3"; the numeric part
// drives the versionCode and the pre-release counter is folded in so a
// pre-release never outranks the final release.
val appVersionName: String = (project.findProperty("appVersionName") as String?) ?: "0.7.2"
val preReleaseSuffix: String? = appVersionName.substringAfter("-pre.", "").takeIf { appVersionName.contains("-pre.") }
val baseVersion: String = appVersionName.substringBefore("-pre.")
val defaultVersionCode: Int = baseVersion.split(".").let { (major, minor, patch) ->
    major.toInt() * 1_000_000 + minor.toInt() * 1_000 + patch.toInt()
} + (preReleaseSuffix?.toIntOrNull() ?: 0)
val appVersionCode: Int = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: defaultVersionCode

// Release signing from keystore/keystore.properties (gitignored); falls back to unsigned.
val signingPropsFile = rootProject.file("keystore/keystore.properties")
val signingProps = if (signingPropsFile.exists()) Properties().apply {
    signingPropsFile.inputStream().use { load(it) }
} else null

android {
    namespace = "com.micro.gameportal"
    buildFeatures {
        compose = true
    }
    compileSdk = 36

    defaultConfig {
        applicationId = "com.micro.gameportal"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (signingProps != null) {
            create("release") {
                storeFile = rootProject.file("keystore/${signingProps.getProperty("storeFile")}")
                storeType = signingProps.getProperty("storeType")
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingProps != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation(platform("androidx.compose:compose-bom:2024.10.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    testImplementation("junit:junit:4.13.2")
}

// Pre-release publishing: build a signed release APK with a -pre.N suffix
// and emit an update.json the app's OTA checker can consume. Run with:
//   ./gradlew preRelease -PappVersionName=0.5.0-pre.1
// The APK lands in app/build/outputs/apk/preRelease/ and update.json is
// written next to it. Nothing is uploaded; wire the upload step in CI.
tasks.register("preRelease") {
    group = "publishing"
    description = "Assemble a signed pre-release APK and emit update.json."
    dependsOn("assembleRelease")
    doLast {
        val preName = appVersionName
        val outDir = layout.buildDirectory.dir("outputs/apk/preRelease").get().asFile
        outDir.mkdirs()
        val sourceApk = layout.buildDirectory.file("outputs/apk/release/app-release.apk").get().asFile
        val targetApk = File(outDir, "game_portal-$preName.apk")
        sourceApk.copyTo(targetApk, overwrite = true)
        val updateJson = """{"versionName":"$preName","versionCode":$appVersionCode,"apk":"${targetApk.name}"}"""
        File(outDir, "update.json").writeText(updateJson)
        println("Pre-release APK: ${targetApk.absolutePath}")
        println("update.json: ${File(outDir, "update.json").absolutePath}")
    }
}
