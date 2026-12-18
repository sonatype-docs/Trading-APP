import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use(::load)
}

android {
    namespace = "com.btcusdt.lab"
    compileSdk = 36
    ndkVersion = "29.0.14206865"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    defaultConfig {
        applicationId = "com.aistudio.btcusdtlab.kxmzqr"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("releaseConfig") {
            val ksPath = keystoreProps.getProperty("storeFile")
            if (!ksPath.isNullOrBlank() && rootProject.file(ksPath).exists()) {
                storeFile = rootProject.file(ksPath)
                storePassword = keystoreProps.getProperty("storePassword", "")
                keyAlias = keystoreProps.getProperty("keyAlias", "")
                keyPassword = keystoreProps.getProperty("keyPassword", "")
            } else {
                storeFile = file("${rootDir}/debug.keystore")
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("releaseConfig")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    sourceSets {
        getByName("main") {
            assets.directories.add("build/generated/repoAssets")
        }
    }
}

val verifyFundingPipsAssets by tasks.registering {
    doLast {
        val base = rootProject.file("local-data/fundingpips-sim1-m1/packed")
        val required = listOf("BTCUSD", "XAUUSD", "XAGUSD", "NDX100", "SPX500")
        require(required.all { base.resolve("$it.fpm1.gz").isFile } && base.resolve("manifest.json").isFile) {
            "FundingPips M1 assets are missing; run python3 scripts/pack-fundingpips-m1.py"
        }
    }
}

val copyRepoAssets by tasks.registering(Copy::class) {
    dependsOn(verifyFundingPipsAssets)
    into(file("build/generated/repoAssets"))

    from(rootProject.file("reports/supertrend-mobile-shortlist.json")) {
        into("data")
    }
    from(rootProject.file("local-data/fundingpips-sim1-m1/packed")) {
        include("*.fpm1.gz", "manifest.json")
        into("data/mt5")
    }

    from(rootProject.file(".backups/candles-20261120T041826Z/dist/hourly.json")) {
        into("data")
    }
    from(rootProject.file(".backups/candles-20261120T041826Z/dist/coverage.json")) {
        into("data")
    }
    from(rootProject.file("reports/native-bounded-four-zone-partial-pine-2021-11-18-2026-11-18.json")) {
        into("data")
        rename { "selected_run.json" }
    }
    from(rootProject.file("reports/selected-preset-summary.json")) {
        into("data")
        rename { "selected_summary.json" }
    }
    from(rootProject.file("reports/confluence-study.json")) {
        into("data")
        rename { "confluence_study.json" }
    }
    from(rootProject.file("reports/pretrade-replay-comparison.json")) {
        into("data")
        rename { "pretrade_comparison.json" }
    }
    from(rootProject.file("reports/intrabar-summary.txt")) {
        into("data")
        rename { "intrabar_summary.json" }
    }
    from(rootProject.file("reports/applied-candle-corrections.json")) {
        into("data")
        rename { "candle_corrections.json" }
    }
    from(rootProject.file("reports/selected-all-trades-pretrade.csv")) {
        into("data")
        rename { "pretrade_trades.csv" }
    }
    from(rootProject.file("reports/no-wick-five-year-performance.json")) {
        into("data")
        rename { "no_wick_benchmark.json" }
    }
    from(rootProject.file("reports/market-coverage.json")) {
        into("data")
        rename { "market_coverage.json" }
    }
    from(rootProject.file("strategies")) {
        include("*.pine")
        into("strategies")
    }
}

tasks.named("preBuild").configure {
    dependsOn(copyRepoAssets)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.tukaani:xz:1.12")
    testImplementation("junit:junit:4.13.2")
}
