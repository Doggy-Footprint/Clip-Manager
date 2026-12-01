plugins {
    alias(libs.plugins.clip.android.feature)
}

android {
    namespace = "com.doggy.clip_manager.feature.audioplayer"
}

dependencies {
    implementation(projects.core.data)
}
