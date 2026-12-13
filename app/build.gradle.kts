plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.nipekglassopen"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.nipekglassopen"
        minSdk = 34
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // This sample is installed locally by the release-variant smoke test.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        if (providers.gradleProperty("glassBenchmarks").isPresent) {
            create("benchmark") {
                initWith(getByName("release"))
                matchingFallbacks += "release"
            }
        }
    }
    buildFeatures {
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(project(":nipekglassopen"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

abstract class GenerateReadmeQuickStart : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val readme: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        val snippet = Regex("```kotlin\\s+(import androidx\\.compose\\.foundation\\.background.*?)(?:\\r?\\n)```", RegexOption.DOT_MATCHES_ALL)
            .find(readme.get().asFile.readText())?.groupValues?.get(1)
            ?: error("The complete Compose quick start is missing from README.md.")
        output.file("ReadmeQuickStart.kt").get().asFile.apply {
            parentFile.mkdirs()
            writeText("package com.example.nipekglassopen.readme\n\n" + snippet + "\n")
        }
    }
}

val generateReadmeQuickStart = tasks.register<GenerateReadmeQuickStart>("generateReadmeQuickStart") {
    readme.set(rootProject.layout.projectDirectory.file("README.md"))
    output.set(layout.buildDirectory.dir("generated/readmeQuickStart"))
}

androidComponents.onVariants(androidComponents.selector().withBuildType("debug")) { variant ->
    variant.sources.kotlin?.addGeneratedSourceDirectory(generateReadmeQuickStart, GenerateReadmeQuickStart::output)
}
