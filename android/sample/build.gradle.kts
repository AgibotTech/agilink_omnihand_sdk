plugins { id("com.android.application") }

android {
    namespace = "com.agilink.omnihand.sample"
    buildToolsVersion = "33.0.2"
    compileSdk = 33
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
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    if (findProject(":omnihand") != null) {
        implementation(project(":omnihand"))
    } else {
        val sdkVersion = providers.gradleProperty("omnihandSdkVersion").get()
        val sdkAar = file("libs/omnihand-android-$sdkVersion.aar")
        require(sdkAar.isFile) { "Missing OmniHand SDK: $sdkAar" }
        implementation(files(sdkAar))
        implementation("org.jetbrains.kotlin:kotlin-stdlib:2.3.20")
    }
}
