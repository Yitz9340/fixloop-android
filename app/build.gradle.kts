plugins {
    id("com.android.application")
}

android {
    namespace = "com.yitz.fixloop"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.yitz.fixloop"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core:1.13.1")
}
