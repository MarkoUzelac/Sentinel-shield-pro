import com.android.build.api.variant.BuildConfigField
import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

fun semverCode(versionName: String): Int {
  val core = versionName.substringBefore("-").substringBefore("+")
  val parts = core.split(".")
  if (parts.size != 3) {
    throw GradleException("Invalid semantic version: $versionName")
  }
  val major = parts[0].toIntOrNull()
    ?: throw GradleException("Invalid semantic version major component: $versionName")
  val minor = parts[1].toIntOrNull()
    ?: throw GradleException("Invalid semantic version minor component: $versionName")
  val patch = parts[2].toIntOrNull()
    ?: throw GradleException("Invalid semantic version patch component: $versionName")

  // Encode bounded SemVer components without collisions:
  // major: 0..2099, minor: 0..999, patch: 0..999.
  // This keeps the resulting versionCode below 2,100,000,000.
  if (major !in 0..2099 || minor !in 0..999 || patch !in 0..999) {
    throw GradleException(
      "Version components exceed Android versionCode bounds (major <= 2099, minor/patch <= 999): $versionName"
    )
  }
  val code = major * 1_000_000 + minor * 1_000 + patch
  if (code < 1) {
    throw GradleException("Android versionCode must be positive: $versionName")
  }
  return code
}

val gitVersionName = providers.exec {
  commandLine("git", "describe", "--tags", "--abbrev=0", "--match", "v[0-9]*.[0-9]*.[0-9]*")
  workingDir(rootDir)
  isIgnoreExitValue = true
}.standardOutput.asText.map { raw ->
  val tag = raw.trim().lineSequence().map { it.trim() }.lastOrNull { it.startsWith("v") } ?: ""
  val name = tag.removePrefix("v")
  if (name.matches(Regex("""\d+\.\d+\.\d+([.-].+)?"""))) name else ""
}

val versionNameOverride = providers.gradleProperty("VERSION_NAME")
  .orElse(providers.environmentVariable("VERSION_NAME"))
  .map { it.trim() }
  .filter { it.isNotEmpty() }

val versionCodeOverride = providers.gradleProperty("VERSION_CODE")
  .orElse(providers.environmentVariable("VERSION_CODE"))
  .map { it.trim() }
  .filter { it.isNotEmpty() }

val resolvedVersionName = versionNameOverride
  .orElse(gitVersionName.filter { it.isNotEmpty() })
  .orElse("1.0.0")

val resolvedVersionCode = providers.provider {
  val codeRaw = versionCodeOverride.orNull
  if (!codeRaw.isNullOrBlank()) {
    return@provider codeRaw.toIntOrNull()?.coerceAtLeast(1) ?: 1
  }
  val override = versionNameOverride.orNull
  val git = gitVersionName.orNull.orEmpty()
  if (!override.isNullOrBlank() || git.isNotEmpty()) {
    semverCode(resolvedVersionName.get())
  } else {
    semverCode(resolvedVersionName.get())
  }
}

val releaseKeystorePath = providers.environmentVariable("KEYSTORE_PATH")
  .orElse(providers.gradleProperty("KEYSTORE_PATH"))
  .orElse(providers.provider {
    val bundled = rootProject.file("my-upload-key.jks")
    if (bundled.exists()) bundled.absolutePath else ""
  })
  .map { it.trim() }
  .filter { it.isNotEmpty() && File(it).exists() }

val releaseStorePassword = providers.environmentVariable("STORE_PASSWORD")
  .orElse(providers.gradleProperty("STORE_PASSWORD"))
  .map { it.trim() }
  .filter { it.isNotEmpty() }

val releaseKeyAlias = providers.environmentVariable("KEY_ALIAS")
  .orElse(providers.gradleProperty("KEY_ALIAS"))
  .map { it.trim() }
  .filter { it.isNotEmpty() }
  .orElse("upload")

val releaseKeyPassword = providers.environmentVariable("KEY_PASSWORD")
  .orElse(providers.gradleProperty("KEY_PASSWORD"))
  .map { it.trim() }
  .filter { it.isNotEmpty() }

val aiStudioDebugKeystore = rootProject.file("debug.keystore")

android {
  namespace = "com.uzylabs.sentinelshield.prosec"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.uzylabs.sentinelshield.prosec"
    minSdk = 24
    targetSdk = 36
    versionCode = resolvedVersionCode.get()
    versionName = resolvedVersionName.get()

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // debugConfig keeps the UZY LABS debug keystore when that file is present.
  // Release signing is taken from KEYSTORE_PATH / STORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD
  // (environment or Gradle properties). The keystore is never committed.
  signingConfigs {
    create("release") {
      val keystore = releaseKeystorePath.orNull
      if (keystore != null) {
        storeFile = file(keystore)
        storePassword = releaseStorePassword.orNull
        keyAlias = releaseKeyAlias.get()
        keyPassword = releaseKeyPassword.orNull
      }
    }
    create("debugConfig") {
      if (aiStudioDebugKeystore.exists()) {
        storeFile = aiStudioDebugKeystore
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
      }
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      signingConfig = if (aiStudioDebugKeystore.exists()) {
        signingConfigs.getByName("debugConfig")
      } else {
        signingConfigs.getByName("debug")
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    isCoreLibraryDesugaringEnabled = true
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  lint {
    abortOnError = true
    checkReleaseBuilds = true
    xmlReport = true
    htmlReport = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        val preCachedRobolectric = file("/home/appuser/.m2/repository/org/robolectric/android-all-instrumented")
        val homeRobolectric = file("${System.getProperty("user.home")}/.m2/repository/org/robolectric/android-all-instrumented")
        if (preCachedRobolectric.exists() && !homeRobolectric.exists()) {
          it.systemProperty("user.home", "/home/appuser")
        }
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

tasks.register("validateReleaseSigning") {
  val keystorePath = releaseKeystorePath.orNull
  val storePassword = releaseStorePassword.orNull
  val alias = releaseKeyAlias.orNull
  val keyPassword = releaseKeyPassword.orNull
  doLast {
    val missing = buildList {
      if (keystorePath.isNullOrBlank() || !File(keystorePath).exists()) add("KEYSTORE_PATH (existing keystore file)")
      if (storePassword.isNullOrBlank()) add("STORE_PASSWORD")
      if (alias.isNullOrBlank()) add("KEY_ALIAS")
      if (keyPassword.isNullOrBlank()) add("KEY_PASSWORD")
    }
    if (missing.isNotEmpty()) {
      throw GradleException(
        """
        Signed release is not configured. Missing: ${missing.joinToString(", ")}.

        Local build:
          export KEYSTORE_PATH=/absolute/path/upload.jks
          export STORE_PASSWORD=...
          export KEY_ALIAS=upload
          export KEY_PASSWORD=...
          ./gradlew :app:assembleRelease :app:bundleRelease

        GitHub Actions: add repository secrets KEYSTORE_BASE64, STORE_PASSWORD, KEY_PASSWORD, and KEY_ALIAS.
        The release workflow decodes KEYSTORE_BASE64 and exports KEYSTORE_PATH. Do not commit the keystore.
        See VERIFICATION.md and RELEASE_NOTES.md.

        A debug APK is not a publicly signed release.
        """.trimIndent()
      )
    }
  }
}

tasks.matching {
  it.name == "assembleRelease" || it.name == "bundleRelease"
}.configureEach {
  dependsOn("validateReleaseSigning")
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

// Firebase is optional. Without app/google-services.json the plugin warns and the
// Android build continues. Copy app/google-services.json.example to enable AI Logic.
googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// secrets-gradle-plugin 2.0.1 copies a blank property straight into BuildConfig.
// OpenCellID keys may be empty in .env.example, which otherwise generates
// `public static final String OPENCELLID_API_KEY = ;`. Quote them as empty strings
// without editing .env.example. A non-empty .env value is left for the plugin.
androidComponents {
  onVariants { variant ->
    listOf("OPENCELLID_API_KEY_PRIMARY", "OPENCELLID_API_KEY_SECONDARY", "OPENCELLID_API_KEY").forEach { secretName ->
      val key = readOptionalSecret(secretName)
      if (key.isEmpty()) {
        variant.buildConfigFields!!.put(
          secretName,
          BuildConfigField("String", "\"\"", "Optional OpenCellID token $secretName")
        )
      }
    }
  }
}

fun readOptionalSecret(name: String): String {
  val files = listOf(rootProject.file(".env"), rootProject.file(".env.example"))
  for (file in files) {
    if (!file.exists()) continue
    val line = file.readLines().firstOrNull { raw ->
      val trimmed = raw.trim()
      trimmed.startsWith("$name=") && !trimmed.startsWith("#")
    } ?: continue
    return line.substringAfter("=").trim().removeSurrounding("\"")
  }
  return ""
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.ai)
  implementation(libs.firebase.appcheck.playintegrity)
  // implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.accompanist.permissions)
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
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.security.crypto)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.converter.moshi)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.maplibre.android.sdk)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.play.services.location)
  implementation(libs.retrofit)
  implementation(libs.wireguard.tunnel)
  coreLibraryDesugaring(libs.desugar.jdk.libs)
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
