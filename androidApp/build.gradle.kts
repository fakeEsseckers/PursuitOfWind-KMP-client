import com.android.build.api.variant.BuildConfigField
import id.esseckers.pursuitofwind.buildlogic.JDK_VERSION
import id.esseckers.pursuitofwind.buildlogic.ServerAddressCheckTask
import id.esseckers.pursuitofwind.buildlogic.androidCompileSdk
import id.esseckers.pursuitofwind.buildlogic.androidMinSdk
import id.esseckers.pursuitofwind.buildlogic.androidTargetSdk
import id.esseckers.pursuitofwind.buildlogic.appNamespace
import java.io.StringReader
import java.util.Properties

// Android entry point. AGP 9 compiles Kotlin itself (built-in Kotlin), so no Kotlin Android plugin is applied.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    id("pursuitofwind.quality")
}

android {
    namespace = appNamespace("android")
    compileSdk = androidCompileSdk

    defaultConfig {
        applicationId = providers.gradleProperty("pursuitofwind.applicationId").get()
        minSdk = androidMinSdk
        targetSdk = androidTargetSdk
        // A release carries the version of its tag and a build number that only grows (release.yml); other builds
        // these defaults. Google Play refuses an upload whose versionCode it has seen.
        versionCode = providers.gradleProperty("pursuitofwind.versionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("pursuitofwind.version").getOrElse("0.1.0")
        // The map's engine has no 32-bit x86 build, while other libraries have one. Left to themselves they would let
        // Google Play offer the app to such a device, where no map would open.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    // The release key comes from the environment (CI secrets, or a developer's own shell): nothing about it is in the
    // repository. Without it the release build is still made, unsigned, so R8 is exercised on every machine.
    val releaseKeystore = providers.environmentVariable("RELEASE_KEYSTORE_FILE").orNull
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("RELEASE_KEY_PASSWORD").orNull
            }
        }
    }

    buildTypes {
        release {
            // R8 shrinks and obfuscates. The libraries ship their own keep rules (kotlinx.serialization, Room, Ktor,
            // WorkManager, MapLibre); proguard-rules.pro holds what is the app's own.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    lint {
        warningsAsErrors = true
        checkDependencies = true
        // Version-upgrade nags conflict with the pinned, compatibility-tested toolchain (docs/adr/0003).
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// The server this build talks to. Every build has one; the app has no fake backend to fall back to. The address is
// the first of: -Ppursuitofwind.apiBaseUrl=..., the same key in the git-ignored local.properties (./scripts/setup.sh
// writes it), the API_BASE_URL environment variable. Blank counts as absent. It is an origin, no path.
//
// It is needed when the app is built, not when Gradle is configured: tasks that do not build this app
// (:shared:data:jvmTest, help, an IDE sync) need no address. All three sources are tracked by the configuration cache.
fun Provider<String>.unlessBlank(): Provider<String> = map(String::trim).filter(String::isNotEmpty)

val apiBaseUrl: Provider<String> =
    providers
        .gradleProperty("pursuitofwind.apiBaseUrl")
        .unlessBlank()
        .orElse(
            providers
                .fileContents(isolated.rootProject.projectDirectory.file("local.properties"))
                .asText
                .map { text ->
                    // java.util.Properties reads the file as Android Studio writes it, with `\:` escaped.
                    Properties().apply { load(StringReader(text)) }.getProperty("pursuitofwind.apiBaseUrl").orEmpty()
                }.unlessBlank(),
        ).orElse(providers.environmentVariable("API_BASE_URL").unlessBlank())

// The tasks of the Android plugin that write BuildConfig, one per variant: the address is checked before each.
val buildConfigTasks = mutableListOf<String>()

androidComponents {
    onVariants { variant ->
        val variantName = variant.name.replaceFirstChar(Char::uppercaseChar)
        // Plain HTTP is allowed in debug builds alone (src/debug/res/xml/network_security_config.xml), to reach a server on
        // the developer's machine. Any other build would be made, signed and then refused by Android on every request.
        val debug = variant.buildType == "debug"
        // A build with no address, or with one it cannot use, stops at this task and says why in one line. The value of
        // the field below never fails: Gradle reads it while it stores the configuration cache, and reports a failure
        // there as a problem with the cache.
        val checkServerAddress =
            tasks.register<ServerAddressCheckTask>("check${variantName}ServerAddress") {
                description = "Stops the $variantName build unless it has a server address it can use."
                address.set(apiBaseUrl)
                plainHttpAllowed.set(debug)
            }
        // BuildConfig is generated only after the check, so an address that failed it never reaches an app.
        val buildConfigTask = "generate${variantName}BuildConfig"
        buildConfigTasks += buildConfigTask
        tasks.named { it == buildConfigTask }.configureEach { dependsOn(checkServerAddress) }
        variant.buildConfigFields?.put(
            "API_BASE_URL",
            apiBaseUrl.orElse("").map { BuildConfigField("String", "\"$it\"", "The server this build talks to") },
        )
    }
}

// The check hangs on the Android plugin's task by its name. Should a new version of the plugin name it differently,
// the build says so here instead of making an app whose address nobody checked.
afterEvaluate {
    val missing = buildConfigTasks.filterNot { it in tasks.names }
    if (missing.isNotEmpty()) {
        throw GradleException(
            "The server address is checked before BuildConfig is generated, and this build has no task named " +
                "${missing.joinToString()}. The Android Gradle plugin may have renamed it: attach " +
                "ServerAddressCheckTask to the task that generates BuildConfig now (androidApp/build.gradle.kts).",
        )
    }
}

kotlin {
    jvmToolchain(JDK_VERSION)
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    implementation(projects.shared.app)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.runtime)
    // The map's native engine, drawn with OpenGL ES: it runs on every device the app supports (minSdk 26).
    runtimeOnly(libs.maplibre.compose.runtime.opengl.android)
}
