plugins {
    alias(libs.plugins.android.application)

}

android {
    namespace = "org.TheIza.fortrush.prototype"
    compileSdk { version = release(37) }

    defaultConfig {
        applicationId = "org.TheIza.fortrush.prototype"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug { }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    testBuildType = "release"
}

dependencies {
    implementation("io.github.dokar3:quickjs-kt-android:1.0.18")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

val generatedEngineAssetsDir = layout.buildDirectory.dir("generated/engineAssets").get().asFile
val syncEngineAssets = tasks.register<Sync>("syncEngineAssets") {
    from(rootProject.file("server/cloudflare-poc/src")) {
        include("match-engine.mjs", "match-balance.mjs")
    }
    into(generatedEngineAssetsDir.resolve("engine"))
}
android.sourceSets.getByName("main").assets.srcDir(generatedEngineAssetsDir)
tasks.named("preBuild").configure { dependsOn(syncEngineAssets) }
