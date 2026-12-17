import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Android library module (adapters). AGP 9 compiles Kotlin natively, no kotlin-android plugin. */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("com.android.library")
            extensions.configure<LibraryExtension> {
                compileSdk {
                    version = release(Sdk.COMPILE) { minorApiLevel = Sdk.COMPILE_MINOR }
                }
                defaultConfig {
                    minSdk = Sdk.MIN
                    consumerProguardFiles("consumer-rules.pro")
                }
                compileOptions {
                    sourceCompatibility = Sdk.JAVA
                    targetCompatibility = Sdk.JAVA
                }
                testOptions {
                    unitTests.isIncludeAndroidResources = true
                }
            }
            configureKotlinCompiler()
            configureQuality()

            dependencies {
                add("testImplementation", libs.lib("junit4"))
                add("testImplementation", libs.lib("kotest-assertions"))
                add("testImplementation", libs.lib("kotlinx-coroutines-test"))
            }
        }
}
