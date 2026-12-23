// Carbon's own engines (Aether, Lantern, Serverless, Smart DNS), carried over from Carbon 3.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.carbonvpn.core.engine"
    compileSdk = 37

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)
}
