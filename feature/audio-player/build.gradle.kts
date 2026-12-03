plugins {
    alias(libs.plugins.clip.android.feature)
    alias(libs.plugins.clip.roborazzi)
}

android {
    namespace = "com.doggy.clip_manager.feature.audioplayer"
}

dependencies {
    implementation(projects.core.data)
    testImplementation(libs.androidx.activity.compose)
    testImplementation(libs.androidx.test.core)
}
