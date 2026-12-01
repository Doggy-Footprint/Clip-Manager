plugins {
    alias(libs.plugins.clip.android.feature)
    alias(libs.plugins.clip.roborazzi)
}

android {
    namespace = "com.doggy.clip_manager.feature.audioplayer"
}

dependencies {
    implementation(projects.core.data)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    testImplementation(libs.androidx.activity.compose)
    testImplementation(libs.androidx.test.core)
}
