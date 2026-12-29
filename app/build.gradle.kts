plugins {
    id("com.android.application")
}

android {
    namespace = "com.example.deskclock"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.deskclock"
        minSdk = 26
        targetSdk = 37
        versionCode = 17
        versionName = "3.2.1"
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation("org.shredzone.commons:commons-suncalc:3.11")
    implementation("androidx.core:core-ktx:1.20.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}
