buildscript {
    repositories { google() }
    // The standalone sample also retains the Java 11-compatible Android plugin.
    dependencies { classpath("com.android.tools:r8:8.3.37") }
}

plugins { id("com.android.application") }

android {
    namespace = "com.agilink.omnihand.sample"
    buildToolsVersion = "33.0.2"
    compileSdk = 34
    // Both languages must remain available for the in-app language selector.
    bundle {
        language { enableSplit = false }
    }
    defaultConfig {
        applicationId = "com.agilink.omnihand.sample"
        minSdk = 26
        targetSdk = 33
        versionCode = 1
        versionName = "1.0"
        ndk {
            abiFilters += (providers.gradleProperty("omnihandAbis").orNull ?: "arm64-v8a")
                .split(',').map { it.trim() }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    // AGP 7.4 extracts compressed native libraries to support 16 KB devices.
    packagingOptions {
        jniLibs.useLegacyPackaging = true
        // Keep the prebuilt SDK libraries intact; the sample needs no NDK to strip them.
        jniLibs.keepDebugSymbols += "**/*.so"
        jniLibs.pickFirsts += "**/libc++_shared.so"
    }
}

dependencies {
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("androidx.lifecycle:lifecycle-runtime:2.5.1")
    implementation("com.google.guava:guava:27.0.1-android")
    val visionVersion = providers.gradleProperty("omnihandVisionVersion").orNull ?: "0.7.0"
    implementation("com.agilink:omnihand-vision-android:$visionVersion")
    testImplementation("junit:junit:4.13.2")
    if (findProject(":omnihand") != null) {
        implementation(project(":omnihand"))
    } else {
        val sdkVersion = providers.gradleProperty("omnihandSdkVersion").get()
        implementation("com.agilink:omnihand-android:$sdkVersion")
    }
}
