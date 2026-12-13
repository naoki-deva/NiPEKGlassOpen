plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "glass.nipek.compat"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }
    defaultConfig { minSdk = 34 }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    compileOnly("io.github.naoki-deva:nipek-glass-open:1.0.0")
    // Explicitly provide the types in the published library's Compose API on the compile classpath.
    compileOnly(libs.androidx.compose.foundation)
    compileOnly(libs.androidx.compose.material3)
}
