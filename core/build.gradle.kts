plugins {
    alias(libs.plugins.kotlin.jvm)
}

// :core is plain Kotlin. Nothing here may import Android, which is what keeps the
// prediction engine, gesture rules and privacy policy unit-testable on a JVM.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(libs.javax.inject)
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
}
