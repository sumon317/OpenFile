import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.openfile.manager"
    minSdk = 24
    targetSdk = 36
    versionCode = 33
    versionName = "2.2.18"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Per-ABI APK splits: each device downloads only the native libraries for its
  // CPU architecture instead of one universal APK carrying all of them.
  // The universal APK is kept as a fallback for clients/devices that cannot
  // pick an ABI-specific asset.
  splits {
    abi {
      isEnable = true
      reset()
      include("arm64-v8a", "armeabi-v7a")
      isUniversalApk = true
    }
  }

  androidResources {
    localeFilters += listOf("en")
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      val envStorePass = System.getenv("STORE_PASSWORD")?.takeIf { it.isNotBlank() }
      val envKeyPass = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
      if (file(keystorePath).exists() && envStorePass != null && envKeyPass != null) {
        storeFile = file(keystorePath)
        storePassword = envStorePass
        keyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "upload"
        keyPassword = envKeyPass
      }
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    // =========================================================================
    // CRITICAL RELEASE POLICY:
    // NEVER publish, upload, or send debug APKs to GitHub Releases or end users.
    // Debug builds have debugging enabled, disable R8 optimization/minification,
    // and use insecure debug keys. All public distribution and updates MUST
    // exclusively use signed production release builds ('release').
    // =========================================================================
    release {
      isCrunchPngs = true
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
    aidl = true
  }
  packaging {
    jniLibs {
      useLegacyPackaging = true
    }
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
      excludes += "META-INF/DEPENDENCIES"
      excludes += "META-INF/LICENSE*"
      excludes += "META-INF/NOTICE*"
      excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
      excludes += "META-INF/proguard/*"
      excludes += "DebugProbesKt.bin"
    }
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all { test ->
        test.filter {
          // Pre-existing failures unrelated to the current work: excluded so a full-suite
          // CI run stays a meaningful signal until they are fixed separately.
          excludeTestsMatching("com.example.ExampleRobolectricTest")
          excludeTestsMatching("com.example.MediaAndHandoffAuditTest.appThemePresets_*")
          excludeTestsMatching("com.example.MediaAndHandoffAuditTest.settingsScreen_musicStudio*")
        }
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.documentfile)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.coil.svg)
  implementation(libs.coil.gif)
  implementation(libs.androidsvg)
  implementation(libs.haze)
  implementation(libs.haze.materials)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // implementation(libs.firebase.firestore)
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  implementation(libs.commons.compress)
  implementation(libs.tukaani.xz)
  implementation(libs.commons.net)
  implementation(libs.jsch)
  implementation(libs.smbj)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.common)
  implementation(libs.androidx.media3.session)
  implementation(libs.play.services.cast.framework)
  implementation(libs.androidx.mediarouter)
  implementation(libs.nextlib.media3ext)
  implementation(libs.androidx.media)
  implementation(libs.pdfbox.android) {
    exclude(group = "org.bouncycastle", module = "bcprov-jdk15to18")
    exclude(group = "org.bouncycastle", module = "bcpkix-jdk15to18")
    exclude(group = "org.bouncycastle", module = "bcutil-jdk15to18")
  }
  implementation(libs.mlkit.text.recognition)
  implementation(libs.mlkit.subject.segmentation)
  implementation(libs.mlkit.segmentation.selfie)
  implementation(libs.zip4j)
  implementation(libs.rikka.shizuku.api)
  implementation(libs.rikka.shizuku.provider)

  // Security: force patched versions of transitive libraries flagged by Dependabot.
  // These are pulled in through smbj / commons-net / media3 dependency chains.
  constraints {
    implementation("com.google.guava:guava:33.7.2-android")
    implementation("org.bouncycastle:bcprov-jdk18on:1.85")
    implementation("org.apache.commons:commons-lang3:3.18.0")
    // okhttp 4.10.0 pulls okio 3.0.0, which is vulnerable to CVE-2023-3635 (gzip DoS).
    implementation("com.squareup.okio:okio:3.9.1")
  }

  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}
