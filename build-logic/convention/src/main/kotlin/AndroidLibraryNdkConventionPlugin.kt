import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidLibraryNdkConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("clip.android.library")
        extensions.configure<LibraryExtension> {
            defaultConfig {
                ndk {
                    abiFilters += listOf("arm64-v8a", "x86_64")
                }
                externalNativeBuild {
                    cmake {
                        arguments += "-DANDROID_STL=c++_shared"
                    }
                }
            }
            externalNativeBuild {
                cmake {
                    path = file("src/main/cpp/CMakeLists.txt")
                }
            }
            packaging {
                jniLibs {
                    pickFirsts += "**/libc++_shared.so"
                }
            }
        }
    }
}
