plugins {
    alias(libs.plugins.clip.android.library.compose)
}

android {
    namespace = "com.doggy.clip_manager.core.testing"
}

dependencies {
    api(projects.core.data)
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
    implementation(libs.androidx.compose.ui.test.junit4)
    implementation(libs.androidx.core.ktx)
    implementation(libs.robolectric)

    testImplementation(libs.androidx.activity.compose)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
