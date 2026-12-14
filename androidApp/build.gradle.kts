import com.android.build.api.variant.BuildConfigField
import io.github.esseckers.pursuitofwind.buildlogic.JDK_VERSION
import io.github.esseckers.pursuitofwind.buildlogic.androidCompileSdk
import io.github.esseckers.pursuitofwind.buildlogic.androidMinSdk
import io.github.esseckers.pursuitofwind.buildlogic.androidTargetSdk
import io.github.esseckers.pursuitofwind.buildlogic.appNamespace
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
        applicationId = appNamespace()
        minSdk = androidMinSdk
        targetSdk = androidTargetSdk
        // A release carries the version of its tag and a build number that only grows (release.yml); other builds
        // these defaults. Google Play refuses an upload whose versionCode it has seen.
        versionCode = providers.gradleProperty("pursuitofwind.versionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("pursuitofwind.version").getOrElse("0.1.0")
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
// It is resolved when BuildConfig is generated, not when Gradle is configured: tasks that do not build this app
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
        .map { address ->
            // The same rule as Environment.Remote in :shared:data, so a bad address fails the build, not the app's start.
            val origin = address.substringAfter("://", missingDelimiterValue = "")
            val isOrigin =
                (address.startsWith("https://") || address.startsWith("http://")) &&
                    origin.isNotEmpty() &&
                    origin.none { it in "/?#\"\\" || it.isWhitespace() }
            if (!isOrigin) {
                throw GradleException(
                    "The server address '$address' is not an origin. Use http:// or https:// and a host, with no path, " +
                        "query or fragment, for example https://api.example.com.",
                )
            }
            address
        }

androidComponents {
    onVariants { variant ->
        // Plain HTTP is allowed in debug builds alone (src/debug/res/xml/network_security_config.xml), to reach a server on
        // the developer's machine. Any other build would be made, signed and then refused by Android on every request.
        val debug = variant.buildType == "debug"
        variant.buildConfigFields?.put(
            "API_BASE_URL",
            providers.provider {
                val address = apiBaseUrl.orNull
                if (address == null) {
                    throw GradleException(
                        "This build has no server address. Give it one of three ways: run ./scripts/setup.sh (it writes " +
                            "pursuitofwind.apiBaseUrl to local.properties), pass " +
                            "-Ppursuitofwind.apiBaseUrl=https://api.example.com, or set the API_BASE_URL environment " +
                            "variable. The address is an origin, without a path.",
                    )
                }
                if (!debug && !address.startsWith("https://")) {
                    throw GradleException(
                        "The server address '$address' is plain HTTP, which only a debug build may use. Give this build an " +
                            "https:// address.",
                    )
                }
                BuildConfigField("String", "\"$address\"", "The server this build talks to")
            },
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
