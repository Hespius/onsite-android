plugins {
    alias(libs.plugins.onsite.android.library)
}

android {
    namespace = "io.github.hespius.onsite.adapter.notification"
}

dependencies {
    implementation(projects.domain)
    implementation(libs.androidx.core.ktx)
    implementation(libs.javax.inject)
}
