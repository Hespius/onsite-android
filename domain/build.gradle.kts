plugins {
    alias(libs.plugins.onsite.jvm.library)
}

dependencies {
    // The domain knows nothing about Android or any framework: only the Kotlin stdlib,
    // coroutines (pure Kotlin) and java.time.
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
