import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.FileInputStream
import java.lang.module.ModuleFinder.compose
import java.util.*

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
}

val keystoreProperties = Properties().apply {
    val keystorePropertiesFile = rootProject.file("keystore.properties")
    if(!keystorePropertiesFile.exists()) return@apply
    load(FileInputStream(keystorePropertiesFile))
}

android {
    namespace = "com.mrboomdev.catlauncher"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.mrboomdev.catlauncher"
        manifestPlaceholders["app_name"] = "CatLauncher"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        //noinspection EditedTargetSdkVersion
        targetSdk = 37
        compileSdk = 37
        compileSdkMinor = 1
        minSdk = 24

        versionName = "1.0.0"
        versionCode = 1
    }

    signingConfigs {
        create("release") {
            keyAlias = keystoreProperties["keyAlias"] as String?
            keyPassword = keystoreProperties["keyPassword"] as String?
            storeFile = keystoreProperties["storeFile"]?.let { file(it as String) }
            storePassword = keystoreProperties["storePassword"] as String?
        }
    }

    buildTypes {
        debug {
            manifestPlaceholders["app_name"] = "CatLauncherD"
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        
        release {
            versionNameSuffix = "-release"
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.compose.activity)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.room3.runtime)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation("com.google.accompanist:accompanist-drawablepainter:0.37.3")
    implementation("io.github.dokar3:chiptextfield-m3:0.7.3")
    implementation("com.github.idapgroup:Snowfall:0.9.10")
    implementation("com.cheonjaeung.compose.grid:grid:2.9.0")
    ksp(libs.room3.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(libs.junit.android)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}