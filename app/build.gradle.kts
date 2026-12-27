plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.deskclock"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.deskclock"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "2.6.1"
    }

    // 固定签名：每次 CI 构建签名一致，才能覆盖安装升级。
    // 只是个人侧载用，密码公开无妨。
    signingConfigs {
        create("fixed") {
            storeFile = file("deskclock.keystore")
            storePassword = "deskclock"
            keyAlias = "deskclock"
            keyPassword = "deskclock"
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("fixed")
        }
    }


    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation("org.shredzone.commons:commons-suncalc:3.11")
    implementation("androidx.core:core-ktx:1.13.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
