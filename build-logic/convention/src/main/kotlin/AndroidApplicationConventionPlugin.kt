import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("com.android.application")
            extensions.configure<ApplicationExtension> {
                compileSdk {
                    version = release(Sdk.COMPILE) { minorApiLevel = Sdk.COMPILE_MINOR }
                }
                defaultConfig {
                    minSdk = Sdk.MIN
                    targetSdk = Sdk.TARGET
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
        }
}
