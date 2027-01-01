plugins {
    alias(libs.plugins.clip.android.feature)
    alias(libs.plugins.clip.roborazzi)
}

android {
    namespace = "com.doggy.clip_manager.feature.network"
}

val sambaServers = providers.gradleProperty("clip.samba")

tasks.withType<Test>().configureEach {
    filter {
        if (sambaServers.isPresent) includeTestsMatching("*SambaTest") else excludeTestsMatching("*SambaTest")
    }
    sambaServers.orNull?.let { systemProperty("clip.samba", it) }
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.handoff)
    implementation(projects.core.model)
    implementation(projects.core.operation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.smbj)

    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)
}
