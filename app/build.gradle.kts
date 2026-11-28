plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
}

android {
    namespace = "com.example.uvereats"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.uvereats"
        minSdk = 24
        targetSdk = 37
        versionCode = 4
        versionName = "1.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures{
        viewBinding = true
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    implementation("org.osmdroid:osmdroid-android:6.1.20")

    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")

    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Caché y carga rápida de imágenes desde URL
    implementation("io.coil-kt:coil:2.7.0")
    // Cliente HTTP para subir imágenes comprimidas a Cloudinary
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Deslizar hacia abajo para actualizar directorio (Bloque B)
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    // Soporte para viewModels() compartido entre Activity y Fragments (Bloque B)
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")
}