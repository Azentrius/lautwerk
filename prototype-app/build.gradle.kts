// SPDX-License-Identifier: Apache-2.0
plugins {
    id("com.android.application")
}
val appVersionCode: Int by rootProject.extra

android {
    namespace = "com.azentrius.lautwerk.prototype"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "com.azentrius.lautwerk.prototype"
        minSdk = 28
        targetSdk = 36
        versionCode = appVersionCode
        versionName = "${project.version}-prototype"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    flavorDimensions += "surface"
    productFlavors {
        create("phone") {
            dimension = "surface"
            applicationIdSuffix = ".phone"
            buildConfigField("boolean", "DHU_EXPERIMENT", "false")
        }
        create("dhu") {
            dimension = "surface"
            applicationIdSuffix = ".dhu"
            buildConfigField("boolean", "DHU_EXPERIMENT", "true")
            manifestPlaceholders["carHandoffExperiment"] = providers.gradleProperty("carHandoffExperiment")
                .map { require(it == "true" || it == "false"); it }.getOrElse("false")
            manifestPlaceholders["carHandoffEntry"] = providers.gradleProperty("carHandoffEntry")
                .map { require(it == "launcher" || it == "assist"); it }.getOrElse("launcher")
            manifestPlaceholders["nativeControlsExperiment"] = providers.gradleProperty("nativeControlsExperiment")
                .map {
                    require(it == "true" || it == "false")
                    require(it != "true" || providers.gradleProperty("carHandoffExperiment").orNull == "true") {
                        "Native controls require the explicit car handoff experiment."
                    }
                    it
                }.getOrElse("false")
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }

// A diagnostic category placeholder must never become a distributable release.
androidComponents {
    beforeVariants(selector().withBuildType("release").withFlavor("surface" to "dhu")) {
        it.enable = false
    }
}

dependencies {
    implementation(project(":settings"))
    implementation(project(":core"))
    "dhuImplementation"(project(":car-ui"))
    "androidTestDhuImplementation"(project(":speech-output"))
    "androidTestDhuImplementation"(project(":voice"))
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    "androidTestDhuImplementation"("androidx.car.app:app-testing:1.9.0-alpha03") {
        // Device tests must not load Robolectric service providers.
        exclude(group = "org.robolectric")
    }
}
