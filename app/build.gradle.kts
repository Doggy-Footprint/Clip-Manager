import java.util.Properties

plugins {
    alias(libs.plugins.clip.android.application)
    alias(libs.plugins.clip.android.application.compose)
    alias(libs.plugins.clip.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.doggy.clip_manager"

    compileOptions.isCoreLibraryDesugaringEnabled = true
    defaultConfig {
        applicationId = "com.doggy.clip_manager"
        versionCode = 1
        versionName = "1.0"

        ndk {
            // core:player ships FFmpeg libs only for these ABIs.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    val keystoreProps = rootProject.file("keystore.properties")
        .takeIf { it.exists() }
        ?.let { file -> Properties().apply { file.inputStream().use { load(it) } } }

    signingConfigs {
        if (keystoreProps != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (keystoreProps != null) {
                signingConfig = signingConfigs.getByName("release")
            }
            optimization {
                enable = false
            }
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(projects.core.editor)
    implementation(projects.core.extensionApi)
    implementation(projects.core.model)
    implementation(projects.core.ui)
    implementation(projects.feature.sidelayer)
    implementation(projects.feature.editor)
    implementation(projects.feature.mainlayer)
    implementation(libs.media3.common)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.serialization.json)

    // Optional extension modules discovered from `extensionModules.dir` in local.properties (see settings.gradle.kts).
    rootProject.subprojects
        .filter { it.path.startsWith(":ext:") }
        .forEach { extModule -> implementation(project(extModule.path)) }

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
