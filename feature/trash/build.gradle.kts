plugins {
    alias(libs.plugins.clip.android.feature)
}

android {
    namespace = "com.doggy.clip_manager.feature.trash"
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.operation)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
