plugins {
    alias(libs.plugins.onsite.android.library)
    alias(libs.plugins.onsite.android.compose)
}

android {
    namespace = "io.github.hespius.onsite.adapter.widget"
}

dependencies {
    implementation(projects.domain)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.javax.inject)
    implementation(libs.material.kolor)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.glance.appwidget.testing)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
}
