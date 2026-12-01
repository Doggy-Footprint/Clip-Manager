import java.util.Properties

plugins {
    alias(libs.plugins.clip.android.application)
    alias(libs.plugins.clip.android.application.compose)
    alias(libs.plugins.clip.hilt)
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
    implementation(projects.core.designsystem)
    implementation(projects.core.extensionApi)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Feature modules and the optional extension modules from `extensionModules.dir` are discovered by
    // settings.gradle.kts. Each registers itself through core:extension-api, so app includes them all
    // without naming any.
    rootProject.subprojects
        .filter { it.path.startsWith(":feature:") || it.path.startsWith(":ext:") }
        .forEach { module -> implementation(project(module.path)) }

    // ClipAppTest binds a MediaSource of known entries into the production graph.
    testImplementation(projects.core.data)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
