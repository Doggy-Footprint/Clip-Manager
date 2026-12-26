plugins {
    alias(libs.plugins.clip.android.library.compose)
}

android {
    namespace = "com.doggy.clip_manager.core.handoff"
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.data)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.compose.ui)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}
