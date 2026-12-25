plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

apply(from = file("gradle/map-assets.gradle.kts"))
apply(from = rootProject.file("gradle/android-app-testing.gradle.kts"))

val glanceMapVersionName = providers.gradleProperty("glanceMapVersionName").get()
val glanceMapWearVersionCode = providers.gradleProperty("glanceMapWearVersionCode").get().toInt()
val gitSha =
    providers
        .exec {
            commandLine("git", "rev-parse", "--short=12", "HEAD")
        }.standardOutput
        .asText
        .map { it.trim().ifBlank { "unknown" } }
        .orElse("unknown")
val gitBranch =
    providers
        .exec {
            commandLine("git", "rev-parse", "--abbrev-ref", "HEAD")
        }.standardOutput
        .asText
        .map { it.trim().ifBlank { "unknown" } }
        .orElse("unknown")
val releaseStoreFile =
    providers
        .gradleProperty("android.injected.signing.store.file")
        .orElse(providers.gradleProperty("RELEASE_STORE_FILE"))
        .orElse(providers.environmentVariable("RELEASE_STORE_FILE"))
val releaseStorePassword =
    providers
        .gradleProperty("android.injected.signing.store.password")
        .orElse(providers.gradleProperty("RELEASE_STORE_PASSWORD"))
        .orElse(providers.environmentVariable("RELEASE_STORE_PASSWORD"))
val releaseKeyAlias =
    providers
        .gradleProperty("android.injected.signing.key.alias")
        .orElse(providers.gradleProperty("RELEASE_KEY_ALIAS"))
        .orElse(providers.environmentVariable("RELEASE_KEY_ALIAS"))
val releaseKeyPassword =
    providers
        .gradleProperty("android.injected.signing.key.password")
        .orElse(providers.gradleProperty("RELEASE_KEY_PASSWORD"))
        .orElse(providers.environmentVariable("RELEASE_KEY_PASSWORD"))
val hasReleaseSigning =
    releaseStoreFile.isPresent &&
        releaseStorePassword.isPresent &&
        releaseKeyAlias.isPresent &&
        releaseKeyPassword.isPresent
val projectTaskPrefix = "${project.path.lowercase()}:"
val releaseArtifactTaskRequested =
    gradle.startParameter.taskNames.any { taskName ->
        val normalized = taskName.lowercase()
        val targetsThisProject =
            normalized.startsWith(projectTaskPrefix) || !normalized.contains(":")
        targetsThisProject &&
            normalized.contains("release") &&
            listOf("bundle", "assemble", "publish").any(normalized::contains)
    }

if (releaseArtifactTaskRequested && !hasReleaseSigning) {
    throw GradleException(
        "Missing release signing properties. Release artifacts must not be debug-signed. " +
            "Use Android Studio's Generate Signed Bundle/APK flow, or define RELEASE_STORE_FILE, " +
            "RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS, and RELEASE_KEY_PASSWORD in local/private " +
            "Gradle properties or environment variables.",
    )
}

android {
    namespace = "com.glancemap.glancemapwearos"
    // Compose 1.13 (BOM 2026.12) needs API 37.1 to compile against; the apps still run on older versions.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.glancemap.glancemapwearos"
        minSdk = 28
        targetSdk = 36
        versionCode = glanceMapWearVersionCode
        versionName = glanceMapVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
        buildConfigField("String", "GIT_SHA", "\"${gitSha.get()}\"")
        buildConfigField("String", "GIT_BRANCH", "\"${gitBranch.get()}\"")
        buildConfigField(
            "boolean",
            "RECORDING_WAKE_LOCK_EXPERIMENT",
            providers
                .gradleProperty("recordingWakeLockExperiment")
                .map { it.toBooleanStrict() }
                .orElse(false)
                .get()
                .toString(),
        )
        buildConfigField(
            "boolean",
            "RECORDING_HEALTH_SERVICES_EXPERIMENT",
            providers
                .gradleProperty("recordingHealthServicesExperiment")
                .map { it.toBooleanStrict() }
                .orElse(false)
                .get()
                .toString(),
        )

        // Online maps; only the onlineMapTrial build type turns this on.
        buildConfigField("boolean", "WATCH_ONLINE_MAP_TRIAL", "false")

        // 2MB channel buffer (tune if you measured better throughput)
        manifestPlaceholders["channelBufferSize"] = "2097152"
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(releaseStoreFile.get())
                storePassword = releaseStorePassword.get()
                keyAlias = releaseKeyAlias.get()
                keyPassword = releaseKeyPassword.get()
            }
        }
    }

    buildTypes {
        release {
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            signingConfig =
                if (hasReleaseSigning) {
                    signingConfigs.getByName("release")
                } else {
                    signingConfigs.getByName("debug")
                }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }

        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }

        // Installs next to the normal app, for trying online maps on a real watch.
        create("onlineMapTrial") {
            initWith(getByName("debug"))
            matchingFallbacks += listOf("debug")
            applicationIdSuffix = ".onlinemaptrial"
            versionNameSuffix = "-online-map-trial"
            isDebuggable = false
            buildConfigField("boolean", "WATCH_ONLINE_MAP_TRIAL", "true")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    bundle {
        language {
            // Keep all supported languages available offline when changed from the watch.
            enableSplit = false
        }
        density {
            enableSplit = true
        }
        abi {
            enableSplit = true
        }
    }

    lint {
        // Resource constants can inline placeholder IDs and crash string lookups.
        fatal += "NonConstantResourceId"
        // Work around a lint internal crash in ActivityIconColorDetector on this project.
        disable += "ActivityIconColor"
        // Current transfer pipeline still relies on BIND_LISTENER-based listener service.
        disable += "WearableBindListener"
        // Temporarily skip release-gating lint because lintAnalyzeRelease stalls/crashes on this project.
        checkReleaseBuilds = false
    }

    sourceSets {
        getByName("main") {
            kotlin.directories.add(rootProject.file("shared-map-motion/src/main/kotlin").absolutePath)
            kotlin.directories.add(rootProject.file("shared-ble-sensors/src/main/kotlin").absolutePath)
            assets {
                directories.add(rootProject.file("shared-theme-assets").absolutePath)
            }
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation("earth.worldwind:worldwind:2.2.1") {
        // Mapsforge provides the same AndroidSVG classes.
        exclude(group = "com.caverock", module = "androidsvg-aar")
    }
    // JVM counterpart of Android's built-in JSON classes for draft checkpoint regression tests.
    testImplementation("org.json:json:20260814")
    // JVM XmlPull parser; android.jar only has stubs, so GPX parsing returned empty tracks in unit tests.
    testImplementation("net.sf.kxml:kxml2:2.3.0")
    implementation(platform(libs.compose.bom))

    // Compose / Wear
    implementation(libs.ui)
    implementation(libs.ui.graphics)
    implementation(libs.activity.compose)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.navigation)
    implementation(libs.wear.compose.material3)
    implementation(libs.ui.tooling.preview)
    debugImplementation(libs.ui.tooling)

    implementation(libs.core.splashscreen)
    implementation(libs.material.icons.extended)

    // ✅ Navigation Compose (REQUIRED for NavHost / composable / rememberNavController)
    implementation(libs.navigation.compose)
    implementation(libs.navigation.runtime.ktx)

    // AndroidX
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.wear.ongoing)
    implementation(libs.androidx.wear.ambient)
    implementation(libs.androidx.health.services)

    // Play Services / Coroutines
    implementation(libs.play.services.wearable)
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)

    // Mapsforge / SVG
    implementation(libs.mapsforge.map)
    implementation(libs.mapsforge.map.android)
    implementation(libs.mapsforge.themes)
    implementation(libs.androidsvg)
    implementation(project(":brouter-core"))

    // Previews
    implementation(libs.androidx.wear.tooling.preview)

    // OkHttp (for HTTP transfers)
    implementation(libs.okhttp)

    // WorldWind brings in the Ktor client; this sets its version.
    implementation(platform(libs.ktor.bom))

    implementation(project(":transfercontract"))
    implementation(project(":trailcore"))
}
