plugins {
    alias(libs.plugins.onsite.android.library)
    alias(libs.plugins.ksp)
}

android {
    namespace = "io.github.hespius.onsite.adapter.location"
}

dependencies {
    implementation(projects.domain)
    implementation(libs.androidx.core.ktx)
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.concurrent.futures.ktx)
    // Hilt only for @EntryPoint access from receivers/workers; bindings live in :app.
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)
    annotationProcessor(libs.kotlin.metadata.jvm)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
