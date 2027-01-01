plugins {
    alias(libs.plugins.clip.android.feature)
    alias(libs.plugins.clip.roborazzi)
}

android {
    namespace = "com.doggy.clip_manager.feature.imageviewer"
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.operation)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.androidx.test.core)
}
