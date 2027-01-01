plugins {
    alias(libs.plugins.clip.android.feature)
    alias(libs.plugins.clip.roborazzi)
}

android {
    namespace = "com.doggy.clip_manager.feature.trash"
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.operation)

    testImplementation(projects.core.model)
    testImplementation(libs.androidx.activity.compose)
    testImplementation(libs.androidx.test.core)
}
