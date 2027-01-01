plugins {
    alias(libs.plugins.clip.android.feature)
    alias(libs.plugins.clip.android.library.ndk)
    alias(libs.plugins.clip.roborazzi)
}

android {
    namespace = "com.doggy.clip_manager.feature.videoplayer"
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.operation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.media3.common)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)
}
