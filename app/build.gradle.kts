import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/**
 * Release signing. Locally it comes from keystore.properties (git-ignored, next to this file's
 * parent); on CI from environment variables. A clone with neither still builds a release - it
 * falls back to the debug key, which is installable but is NOT the identity users update from.
 */
val keystoreProperties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signingValue(key: String, env: String): String? =
    keystoreProperties.getProperty(key) ?: System.getenv(env)

val releaseStorePath = signingValue("storeFile", "SIGNING_STORE_FILE")
val legacyPackage = providers.gradleProperty("mcLegacy").orNull?.toBooleanStrict() ?: false
val appVersionName = providers.gradleProperty("mcVersionName").orNull ?: "1.2.0"
val versionParts = appVersionName.substringBefore('-').split('.').map(String::toInt)
require(versionParts.size == 3) { "mcVersionName must be a dotted triple: $appVersionName" }
require(!legacyPackage || versionParts[0] * 10000 + versionParts[1] * 100 + versionParts[2] <= 10107) {
    "Legacy package support ends at 1.1.7; 1.1.8 and later must use top.yzc26623.HMCEnhanced"
}
val updateApiUrl = providers.gradleProperty("mcUpdateApiUrl").orNull
    ?: "https://api.github.com/repos/Lewewe/HyperMusicCover-Enhanced/releases"
val localUpdates = updateApiUrl != "https://api.github.com/repos/Lewewe/HyperMusicCover-Enhanced/releases"
require(!localUpdates || updateApiUrl.matches(Regex("http://127\\.0\\.0\\.1:[0-9]+/releases"))) {
    "Test updates must use the local loopback server"
}

android {
    namespace = "com.os4.musiccover"
    compileSdk {
        // miuix 0.9.5 and Compose 1.13 are built against 37.2.
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // The fork has its own installation and LSPosed identity. Enable this package's scope
        // and disable the old module when migrating. Internal classes and probe actions keep
        // their namespace so callers and documented diagnostics remain compatible.
        applicationId = if (legacyPackage) "com.yzc26623.HyperMusicCoverEnhanced" else "top.yzc26623.HMCEnhanced"
        // -PmcIdSuffix=.test installs a second copy beside the real one, to try the app's pages
        // without replacing the module. Layout only: the module answers the real package name alone.
        val idSuffix = findProperty("mcIdSuffix") as String?
        if (idSuffix != null) applicationId += idSuffix
        manifestPlaceholders["appLabel"] = if (idSuffix != null) "HMC-E Test" else "@string/app_name"
        buildConfigField("boolean", "LEGACY", legacyPackage.toString())
        buildConfigField("String", "UPDATE_API_URL", "\"$updateApiUrl\"")
        manifestPlaceholders["localUpdates"] = localUpdates.toString()
        // Nightly builds wear their own launcher icon, so they are told apart from a release.
        val nightly = (findProperty("mcVersionSuffix") as String?)?.startsWith("-nightly") == true
        manifestPlaceholders["appIcon"] = if (nightly) "@mipmap/ic_launcher_nightly" else "@mipmap/ic_launcher_newyear"
        manifestPlaceholders["appRoundIcon"] =
            if (nightly) "@mipmap/ic_launcher_nightly" else "@mipmap/ic_launcher_newyear"
        minSdk = 35
        targetSdk = 37
        // Build properties can override the release version for local test builds.
        versionCode = (findProperty("mcVersionCode") as String?)?.toInt() ?: 10200000
        versionName = appVersionName +
                ((findProperty("mcVersionSuffix") as String?) ?: "")
    }

    sourceSets.getByName("main").res.srcDir(if (legacyPackage) "src/legacy/res" else "src/current/res")
    // Which animated splash icon is this build's default: Nightly has its own.
    val nightlyBuild = (findProperty("mcVersionSuffix") as String?)?.startsWith("-nightly") == true
    sourceSets.getByName("main").res.srcDir(if (nightlyBuild) "src/splash-nightly/res" else "src/splash-stable/res")

    signingConfigs {
        if (releaseStorePath != null) {
            create("release") {
                storeFile = rootProject.file(releaseStorePath)
                storePassword = signingValue("storePassword", "SIGNING_STORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "SIGNING_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // The settings UI drags in Compose and material-icons-extended, which is tens of
            // megabytes of generated icon code that this app uses a handful of. Without R8 the
            // APK is ~47MB; the module's own code is a rounding error either way.
            // proguard-rules.pro keeps the hook classes, which nothing on the classpath calls.
            // -PmcFast skips R8 for on-phone test builds: same key and package, a bigger APK.
            val fast = findProperty("mcFast") == "true"
            isMinifyEnabled = !fast
            isShrinkResources = !fast
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
                ?: signingConfigs.getByName("debug")
            // minSdk 35 never runs on a 32-bit or x86 phone; the other three copies of the one
            // Compose .so are dead weight.
            ndk { abiFilters += "arm64-v8a" }
        }
    }

    // Keep only the locales supported by the app. Library translations for other locales
    // would increase the size of the uncompressed resources.arsc file.
    androidResources {
        localeFilters += listOf("zh", "en", "vi", "ru", "ja", "zh-rTW")
    }

    // Library licence texts, version markers and Kotlin's reflection metadata: nothing at runtime
    // reads them. The licences are credited on the About page instead.
    packaging {
        resources.excludes += listOf(
            "META-INF/**/LICENSE*",
            "META-INF/LICENSE*",
            "META-INF/CONTRIBUTORS.md",
            "META-INF/*.version",
            "META-INF/*.kotlin_module",
            "kotlin/**",
            "DebugProbesKt.bin",
            // UniDic's eight binary tables are downloaded on demand by the optional local
            // transliteration feature. Keep its tokenizer classes, not the 46 MiB data files.
            "com/atilika/kuromoji/unidic/*.bin",
        )
    }

    // Pinned, not left to the platform default. NcmLyrics' health check compares against a
    // song title written as characters, and a javac that read this file as the system codepage
    // would hand it a mangled one - the search would then never find the id it looks for, the
    // endpoint would look permanently dishonest, and no miss would ever be cached again. It
    // builds correctly here only because this toolchain's javac already defaults to UTF-8.
    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // The module and the app both log a full account of the preview pipeline in debug
        // builds and stay quiet in release ones, which needs BuildConfig.DEBUG to exist.
        buildConfig = true
    }
}

// Deflate the dex instead of storing it page-aligned. The default (stored) lets ART mmap it
// straight out of the APK, but this APK is downloaded from GitHub by hand and by the
// self-updater, and stored dex is half its size. LSPosed reads the module's dex into memory
// either way, so SystemUI does not care. Release only: debug keeps the fast install path.
androidComponents {
    onVariants(selector().withBuildType("release")) {
        it.packaging.dex.useLegacyPackaging.set(true)
    }
}

dependencies {
    // Modern Xposed API. compileOnly on purpose: the framework provides it at runtime and
    // packaging it would shadow the real one. Zero bytes in the APK either way.
    compileOnly("io.github.libxposed:api:102.0.0")
    // The app's side of it: LSPosed binds this to the app, which then writes the remote
    // preferences every hooked process reads (the log level) and reads which packages the
    // module is actually enabled in (重启全部作用域). Only the app uses it.
    implementation("io.github.libxposed:service:102.0.0")

    // The lyric parser. Its classes end up in the same dex as Main.java's, so they are also
    // loaded into SystemUI when the module is - see LyricProbe, which is why it has to stay
    // dependency-light and Android-free.
    implementation(libs.lyrics.core)
    // The lyric bridge the LyricProvider plugins publish through. Optional at runtime: when
    // nothing on the device implements it, LyriconSource simply never connects.
    implementation(libs.lyricon.subscriber)

    // Offline Japanese tokenisation and readings.  Unlike the provider's syllable-oriented
    // romanisation, this gives us whole lexical words locally, before the renderer sees a line.
    implementation("com.atilika.kuromoji:kuromoji-unidic:0.9.0")

    // The release notes are Markdown and are rendered as such in the update dialog.
    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.commonmark.ext.autolink)
    implementation(libs.commonmark.ext.task.list.items)
    implementation(libs.androidx.webkit)
    implementation("androidx.window:window:1.5.0")
    // The soft island ends (#55): a rounded polygon with corner smoothing.
    implementation("androidx.graphics:graphics-shapes:1.1.0")

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(libs.miuix.core)
    implementation(libs.miuix.ui)
    implementation(libs.miuix.material)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.icons.symbol)
    implementation(libs.miuix.glass)
    implementation(libs.miuix.squircle)
    implementation("com.github.Lewewe.HyperLiquidGlass:liquidglass-compose:0.3.0")
    implementation(libs.material.icons.extended)

    testImplementation("junit:junit:4.13.2")
    // Use a real JSON implementation for settings migration tests instead of android.jar stubs.
    testImplementation("org.json:json:20231013")
}
