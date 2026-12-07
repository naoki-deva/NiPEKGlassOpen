plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    `maven-publish`
}

val isJitPackBuild = providers.environmentVariable("JITPACK").orNull == "true"
val repositoryUrl = "https://github.com/naoki-deva/NiPEKGlassOpen"

group = if (isJitPackBuild) providers.environmentVariable("GROUP").get() else "glass.nipek.open"
version = if (isJitPackBuild) providers.environmentVariable("VERSION").get() else "1.0.0"

android {
    namespace = "glass.nipek.open"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 34

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    buildFeatures {
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

dependencies {
    api(libs.androidx.core.ktx)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.animation)
    api(libs.androidx.compose.material3)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

publishing {
    publications {
        register<MavenPublication>("release") {
            artifactId = if (isJitPackBuild) providers.environmentVariable("ARTIFACT").get() else "nipek-glass-open"

            afterEvaluate {
                from(components["release"])
            }

            pom {
                name.set("NiPEK Glass Open")
                description.set("NiPEK Glass optical material for Jetpack Compose and Android Views.")
                url.set(repositoryUrl)
                licenses {
                    license {
                        name.set("Mozilla Public License Version 2.0")
                        url.set("https://www.mozilla.org/en-US/MPL/2.0/")
                    }
                }
                scm {
                    url.set(repositoryUrl)
                    connection.set("scm:git:$repositoryUrl.git")
                }
            }
        }
    }
}
