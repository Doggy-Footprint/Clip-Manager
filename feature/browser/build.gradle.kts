plugins {
    alias(libs.plugins.clip.android.feature)
    alias(libs.plugins.clip.roborazzi)
}

android {
    namespace = "com.doggy.clip_manager.feature.browser"
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.handoff)
    implementation(projects.core.model)
    implementation(projects.core.operation)
    implementation(libs.androidx.activity.compose)

    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.zip4j)
}
