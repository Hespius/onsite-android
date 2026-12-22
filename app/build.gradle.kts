import java.util.Properties

plugins {
    alias(libs.plugins.onsite.android.application)
    alias(libs.plugins.onsite.android.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Release signing comes from the environment (CI) or an untracked keystore.properties (local).
val keystoreProps =
    Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }

fun signingValue(
    env: String,
    prop: String,
): String? = System.getenv(env) ?: keystoreProps.getProperty(prop)

android {
    namespace = "io.github.hespius.onsite"

    defaultConfig {
        applicationId = "io.github.hespius.onsite"
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.1.0-dev"
    }

    signingConfigs {
        val storeFile = signingValue("ONSITE_KEYSTORE_FILE", "storeFile")
        if (storeFile != null) {
            create("release") {
                this.storeFile = file(storeFile)
                storePassword = signingValue("ONSITE_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("ONSITE_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("ONSITE_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    androidResources {
        localeFilters += listOf("en", "pt")
    }
}

dependencies {
    implementation(projects.domain)
    implementation(projects.adapter.persistence)
    implementation(projects.adapter.location)
    implementation(projects.adapter.widget)
    implementation(projects.adapter.notification)
    implementation(projects.adapter.plan)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.work.runtime)
    implementation(libs.material.kolor)

    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.navigation.compose)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)
    annotationProcessor(libs.kotlin.metadata.jvm)

    testImplementation(libs.junit4)
    testImplementation(libs.kotest.assertions)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
