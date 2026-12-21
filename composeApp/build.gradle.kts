plugins {
    kotlin("multiplatform")
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("app.cash.sqldelight")
}

kotlin {
    androidTarget()
    jvm("desktop")
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                // M3 Expressive: ButtonGroup/SplitButton/FABMenu/LoadingIndicator/MaterialShapes
                implementation("org.jetbrains.compose.material3:material3:1.12.0-alpha03")
                implementation(compose.ui)
                implementation(compose.components.resources)
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
                implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.7.1")
                implementation("app.cash.sqldelight:runtime:2.4.1")
                implementation("io.ktor:ktor-client-core:3.0.3")
                implementation("io.ktor:ktor-client-content-negotiation:3.0.3")
                implementation("io.ktor:ktor-serialization-kotlinx-json:3.0.3")
            }
        }
        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation("org.jetbrains.compose.ui:ui-test:1.12.2")
            }
        }
        val androidInstrumentedTest by getting {
            dependencies {
                implementation("androidx.test.ext:junit:1.2.1")
                implementation("androidx.test:runner:1.6.2")
                implementation("androidx.test:rules:1.6.1")
                implementation("androidx.compose.ui:ui-test-junit4:1.10.5")
            }
        }
        val androidMain by getting {
            dependencies {
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("androidx.core:core-ktx:1.13.1")
                implementation("com.google.android.gms:play-services-location:21.3.0")
                implementation("com.tom-roush:pdfbox-android:2.0.27.0")
                implementation("app.cash.sqldelight:android-driver:2.4.1")
                implementation("net.zetetic:sqlcipher-android:4.20.0")
                implementation("io.ktor:ktor-client-okhttp:3.0.3")
            }
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("org.apache.pdfbox:pdfbox:2.0.32")
                implementation("app.cash.sqldelight:sqlite-driver:2.4.1") {
                    // SQLDelight's JDBC driver brings Xerial's unencrypted driver; the encrypted fork
                    // provides the same org.sqlite classes.
                    exclude(group = "org.xerial", module = "sqlite-jdbc")
                }
                implementation("io.github.willena:sqlite-jdbc:3.53.4.0")
                // KMP soft-shadow library: the neumorphic material lives on the desktop only
                implementation("io.ktor:ktor-client-cio:3.0.3")
            }
        }
    }
}

dependencies {
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.10.5")
}

android {
    namespace = "app.baki"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.baki.compose"   // coexists with com.baki.desktop
        minSdk = 24
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = providers.gradleProperty("baki.versionCode").get().toInt()
        versionName = providers.gradleProperty("baki.version").get()
        // Personal release target: the phone is arm64-only. Do not ship x86/armeabi
        // SQLCipher natives in the universal APK.
        ndk { abiFilters += "arm64-v8a" }
        // opt-in: build the same app under a separate package id purely to verify an
        // R8-minified build on a device without touching the real installation's data
        if (providers.gradleProperty("bakiVerify").orNull == "true") applicationIdSuffix = ".verify"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        debug {
            // Side-by-side with the release install. Gemini may replace this package freely
            // without touching app.baki.compose or its local data.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // R8: drop unused code and shrink resources. The app ships Compose + Ktor +
            // serialization, most of which the linker can prove is unreachable.
            // Local/low-memory builds can pass -PbakiMinify=false; production keeps R8.
            val minify = providers.gradleProperty("bakiMinify").orNull?.toBoolean() ?: true
            isMinifyEnabled = minify
            isShrinkResources = minify
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    lint {
        // MainActivity is a ComponentActivity, not a FragmentActivity; the check is a false
        // positive that only fires now that R8 runs lintVital on release builds.
        disable += "InvalidFragmentVersionForActivityResult"
    }
    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "META-INF/DEPENDENCIES",
            "META-INF/INDEX.LIST",
            // BouncyCastle post-quantum tables are not used by Baki or SQLCipher.
            "org/bouncycastle/pqc/**",
        )
        // align uncompressed native libs to 16 KB pages (Play requirement)
        jniLibs.useLegacyPackaging = false
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(project.layout.projectDirectory.file("compose-stability.conf"))
}

sqldelight {
    databases {
        create("BakiDatabase") {
            packageName.set("app.baki.db")
            srcDirs.setFrom("src/commonMain/sqldelight")
        }
    }
}

compose.desktop {
    application {
        mainClass = "app.baki.MainKt"
        nativeDistributions {
            targetFormats(org.jetbrains.compose.desktop.application.dsl.TargetFormat.AppImage)
            // JDBC/SQLCipher classes reference java.sql; jpackage otherwise strips it.
            modules("java.sql")
            packageName = "Baki"
            packageVersion = providers.gradleProperty("baki.version").get()
            description = "What your shift really pays"
            vendor = "Baki"
            linux { iconFile.set(project.file("icons/baki.png")) }
        }
    }
}

// Skiko caches into user.home; in this sandbox that path is read-only.
tasks.withType<JavaExec>().configureEach {
    systemProperty("user.home", providers.systemProperty("java.io.tmpdir").get())
    systemProperty("skiko.renderApi", "SOFTWARE")
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "3g"
    systemProperty("user.home", providers.systemProperty("java.io.tmpdir").get())
    // pass the golden-update and preview switches into the test JVM
    systemProperty("baki.golden.update", providers.systemProperty("baki.golden.update").orElse("false").get())
    systemProperty("baki.androidDb", providers.systemProperty("baki.androidDb").orElse("").get())
    systemProperty("baki.preview.modes", providers.systemProperty("baki.preview.modes").orElse("").get())
    systemProperty("baki.preview.screens", providers.systemProperty("baki.preview.screens").orElse("").get())
    systemProperty("baki.preview.shells", providers.systemProperty("baki.preview.shells").orElse("").get())
    systemProperty("baki.testFastKdf", providers.systemProperty("baki.testFastKdf").orElse("true").get())
    // benchmarks print their numbers; keep them visible
    testLogging { showStandardStreams = true }
}

// Keep assertion-free PNG generators out of the fast default regression gate unless opted in
// via -PbakiPreviews=true or invoked directly with --tests app.baki.PhoneShot.
val includePreviews = providers.gradleProperty("bakiPreviews").orNull == "true"
val desktopTestTask = tasks.named<Test>("desktopTest") {
    if (!includePreviews) {
        filter {
            isFailOnNoMatchingTests = false
            excludeTestsMatching("app.baki.PhoneShot")
            excludeTestsMatching("app.baki.PaperViewportTest")
            excludeTestsMatching("app.baki.MapPreview")
        }
    }
}

tasks.register<Test>("renderPreviews") {
    group = "verification"
    description = "Renders PhoneShot dark/light phone & desktop previews into build/preview."
    testClassesDirs = desktopTestTask.get().testClassesDirs
    classpath = desktopTestTask.get().classpath
    outputs.dir(layout.buildDirectory.dir("preview"))
    filter {
        includeTestsMatching("app.baki.PhoneShot")
    }
}
