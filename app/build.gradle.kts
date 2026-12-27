import com.android.build.api.artifact.SingleArtifact
import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.google.services)
}

fun semverCode(versionName: String): Int {
  val match = Regex("""(\d{1,6})\.(\d{1,2})\.(\d{1,2})(?:[.-][A-Za-z0-9.-]+)?""")
    .matchEntire(versionName) ?: throw GradleException("Invalid semantic version: $versionName")
  val (major, minor, patch) = match.destructured
  val code = major.toLong() * 10_000 + minor.toInt() * 100 + patch.toInt()
  require(code in 1L..2_100_000_000L) { "Version is outside the Android versionCode range" }
  return code.toInt()
}

val gitVersionName = providers.exec {
  commandLine("git", "describe", "--tags", "--exact-match", "--match", "v[0-9]*.[0-9]*.[0-9]*")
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
  .orElse(providers.gradleProperty("sentinelVersion"))

val resolvedVersionCode = versionCodeOverride.map { raw ->
  raw.toIntOrNull()?.takeIf { it in 1..2_100_000_000 }
    ?: throw GradleException("VERSION_CODE must be between 1 and 2100000000")
}.orElse(resolvedVersionName.map { semverCode(it) })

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
// Local inspection only. The regular release entry points always require signing.
val unsignedCandidate = providers.gradleProperty("unsignedCandidate")
  .map { it.toBooleanStrict() }.orElse(false).get()

android {
  namespace = "com.uzylabs.sentinelshield.prosec"
  compileSdk { version = release(36) { minorApiLevel = 1 } }
  sourceSets.getByName("main").assets.directories.add("../site/legal")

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
      isDebuggable = false
      isJniDebuggable = false
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (!unsignedCandidate) signingConfig = signingConfigs.getByName("release")
    }
    debug {
      signingConfig = if (aiStudioDebugKeystore.exists()) {
        signingConfigs.getByName("debugConfig")
      } else {
        signingConfigs.getByName("debug")
      }
    }
  }

  // Release users supply their own optional lookup keys in Settings. Do not copy
  // arbitrary .env entries (or developer tokens) into distributable binaries.
  val debugEnv = rootProject.file(".env").takeIf { it.isFile }?.readLines().orEmpty()
  for (name in listOf("OPENCELLID_API_KEY_PRIMARY", "OPENCELLID_API_KEY_SECONDARY", "OPENCELLID_API_KEY")) {
    val value = debugEnv.firstOrNull { it.trimStart().startsWith("$name=") }
      ?.substringAfter('=')?.trim()?.removeSurrounding("\"").orEmpty()
      .replace("\\", "\\\\").replace("\"", "\\\"")
    buildTypes.getByName("debug").buildConfigField("String", name, "\"$value\"")
    buildTypes.getByName("release").buildConfigField("String", name, "\"\"")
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
  val inspectionOnly = unsignedCandidate
  val keystorePath = releaseKeystorePath.orNull
  val storePassword = releaseStorePassword.orNull
  val alias = releaseKeyAlias.orNull
  val keyPassword = releaseKeyPassword.orNull
  doLast {
    check(!inspectionOnly) { "Unsigned inspection cannot be used for a signed release." }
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

// Firebase is optional. Without app/google-services.json the plugin warns and the
// Android build continues.
googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

if (unsignedCandidate) {
  androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    tasks.register<Sync>("stageUnsignedRelease") {
      description = "Stage optimized, unsigned APK and bundle for local inspection only"
      from(variant.artifacts.get(SingleArtifact.APK)) {
        include("*.apk")
      }
      from(variant.artifacts.get(SingleArtifact.BUNDLE)) {
        rename { "app-release-unsigned.aab" }
      }
      into(layout.buildDirectory.dir("outputs/unsignedCandidate"))
    }
  }
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.ai)
  implementation(libs.firebase.appcheck.playintegrity)
  // implementation(libs.firebase.appcheck.recaptcha)
  debugImplementation(libs.firebase.appcheck.debug)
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
