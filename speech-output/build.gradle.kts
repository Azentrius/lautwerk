// SPDX-License-Identifier: Apache-2.0
plugins { id("com.android.library") }
android {
    namespace = "com.azentrius.lautwerk.speech"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig { minSdk = 28 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
dependencies {
    api(project(":core"))
    api(project(":voice"))
}
