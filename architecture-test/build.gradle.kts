plugins {
    alias(libs.plugins.onsite.jvm.library)
}

// Konsist reads the source files of the whole project; it does not depend on the modules themselves.
dependencies {
    testImplementation(libs.konsist)
}

tasks.test {
    // Sources can change without this module's inputs changing.
    outputs.upToDateWhen { false }
}
