import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.gms.google.services)
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) localPropertiesFile.inputStream().use(localProperties::load)
val apiBaseUrl = localProperties.getProperty("fortRushApiBaseUrl", "https://round-king-86b7.izarbelanuza06.workers.dev").trimEnd('/')
val matchmakingBaseUrl = localProperties.getProperty("fortRushMatchmakingBaseUrl", apiBaseUrl).trimEnd('/')
val ktorLanVersion = "3.6.2"
val escapedApiBaseUrl = apiBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")
val escapedMatchmakingBaseUrl = matchmakingBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "org.TheIza.fortrush"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "org.TheIza.fortrush"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "FORT_RUSH_API_BASE_URL", "\"$escapedApiBaseUrl\"")
        buildConfigField("String", "FORT_RUSH_MATCHMAKING_BASE_URL", "\"$escapedMatchmakingBaseUrl\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            versionNameSuffix = "-entrega-20261212"
            manifestPlaceholders["usesCleartextTraffic"] = "true"
        }
        release {
            manifestPlaceholders["usesCleartextTraffic"] = "false"
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets.getByName("test").resources.srcDir(rootProject.file("shared"))
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.googleid)
    implementation(libs.okhttp)
    implementation("io.ktor:ktor-client-core:$ktorLanVersion")
    implementation("io.ktor:ktor-client-cio:$ktorLanVersion")
    implementation("io.ktor:ktor-client-websockets:$ktorLanVersion")
    implementation("io.ktor:ktor-server-core:$ktorLanVersion")
    implementation("io.ktor:ktor-server-cio:$ktorLanVersion")
    implementation("io.ktor:ktor-server-websockets:$ktorLanVersion")
    implementation("io.github.dokar3:quickjs-kt-android:1.0.18")
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

val lanEngineAssets = layout.buildDirectory.dir("generated/lanEngineAssets").get().asFile
val syncLanEngineAssets = tasks.register<Sync>("syncLanEngineAssets") {
    from(rootProject.file("server/cloudflare-poc/src")) {
        include("match-engine.mjs", "match-balance.mjs", "shared-map.mjs", "map-v2.mjs", "lan-engine.mjs")
    }
    into(lanEngineAssets.resolve("lan"))
}
android.sourceSets.getByName("main").assets.srcDir(lanEngineAssets)
tasks.named("preBuild").configure { dependsOn(syncLanEngineAssets) }