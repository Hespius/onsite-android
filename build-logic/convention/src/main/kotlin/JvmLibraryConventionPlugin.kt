import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType

/** Pure Kotlin/JVM module (no Android) tested with JUnit 5 + Kotest assertions. */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")
            extensions.configure<JavaPluginExtension> {
                sourceCompatibility = Sdk.JAVA
                targetCompatibility = Sdk.JAVA
            }
            configureKotlinCompiler()
            configureQuality()

            dependencies {
                add("testImplementation", platform(libs.lib("junit-bom")))
                add("testImplementation", libs.lib("junit-jupiter"))
                add("testImplementation", libs.lib("kotest-assertions"))
                add("testRuntimeOnly", libs.lib("junit-platform-launcher"))
            }
            tasks.withType<Test>().configureEach { useJUnitPlatform() }
        }
}
