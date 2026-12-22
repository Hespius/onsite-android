plugins {
    alias(libs.plugins.onsite.jvm.library)
}

dependencies {
    implementation(projects.domain)

    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
