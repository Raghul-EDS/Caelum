plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.gms.google.services)
}

val signingStoreFile = System.getenv("CAELUM_SIGNING_STORE_FILE")
val signingStorePassword = System.getenv("CAELUM_SIGNING_STORE_PASSWORD")
val signingKeyAlias = System.getenv("CAELUM_SIGNING_KEY_ALIAS")
val signingKeyPassword = System.getenv("CAELUM_SIGNING_KEY_PASSWORD")
val signingValues = listOf(signingStoreFile, signingStorePassword, signingKeyAlias, signingKeyPassword)
val hasPersistentSigning = signingValues.all { !it.isNullOrBlank() }
if (signingValues.any { !it.isNullOrBlank() } && !hasPersistentSigning) {
    throw GradleException("All CAELUM_SIGNING_* values must be configured together.")
}

android {
    namespace = "com.rseeliyur.caelum"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.rseeliyur.caelum"
        minSdk = 28
        targetSdk = 36
        versionCode = 3
        versionName = "1.0.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        
        javaCompileOptions {
            annotationProcessorOptions {
                arguments["room.schemaLocation"] = "$projectDir/schemas"
            }
        }
    }

    if (hasPersistentSigning) {
        signingConfigs.create("persistent") {
            storeFile = file(signingStoreFile!!)
            storePassword = signingStorePassword
            keyAlias = signingKeyAlias
            keyPassword = signingKeyPassword
        }
    }

    buildTypes {
        debug {
            if (hasPersistentSigning) {
                signingConfig = signingConfigs.getByName("persistent")
            }
        }
        release {
            isMinifyEnabled = false
            if (hasPersistentSigning) {
                signingConfig = signingConfigs.getByName("persistent")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    
    implementation(libs.firebase.database)
    implementation(libs.firebase.auth)
    
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
    
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)

    // UI/UX Libraries
    implementation(libs.lottie)
    implementation(libs.glide)
    annotationProcessor(libs.glide.compiler)
    implementation(libs.shimmer)
    implementation(libs.mpandroidchart)
    
    // QR / Barcode
    implementation(libs.zxing.core)
    implementation(libs.zxing.embedded)

    // JSON Parsing
    implementation(libs.gson)

    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
