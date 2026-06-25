plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    kotlin("kapt")
}

android {
    namespace = "com.tiktok.android_app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tiktok.android_app"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // 腾讯地图 SDK 配置
        manifestPlaceholders += mapOf(
            "TENCENT_MAP_KEY" to "EE6BZ-WI3CJ-AHYF5-DPBLK-VZCNF-ZDFBJ"
        )
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    
    // KAPT配置
    kapt {
        useBuildCache = false
        correctErrorTypes = true
        mapDiagnosticLocations = true
    }

    // NDK 配置 - 支持腾讯地图 SDK 原生库
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE"
            excludes += "META-INF/LICENSE.txt"
            excludes += "META-INF/license.txt"
            excludes += "META-INF/NOTICE"
            excludes += "META-INF/NOTICE.txt"
            excludes += "META-INF/notice.txt"
        }
        // 确保 .so 库从 AAR 中正确提取和打包
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.exoplayer)
    implementation(libs.exoplayer.ui)
    implementation(libs.glide)
    implementation(fileTree("libs") { include("*.aar") })
    implementation(libs.viewpager2)
    implementation(libs.constraintlayout)
    implementation(libs.circleimageview)
    implementation(libs.androidx.fragment)
    // Pull-to-refresh container
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.2.0")
    // GridLayout for search tags
    implementation("androidx.gridlayout:gridlayout:1.0.0")
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.gson)
    implementation(libs.pinyin4j)
    implementation(libs.ucrop)
    // Tencent Map SDK (native map) - 使用官方示例项目的版本
    implementation("com.tencent.map:tencent-map-vector-sdk:6.8.0.260113.4a5abb2f.191549524") {
        exclude(group = "com.tencent.map.geolocation", module = "TencentLocationSDK")
    }
    implementation("com.tencent.openmap:foundation:0.8.0.07a0862")
    // Tencent Location SDK for real-time positioning
    implementation("com.tencent.map.geolocation:TencentLocationSdk-openplatform:7.5.4.3") {
        exclude(group = "com.tencent.map.geolocation", module = "TencentLocationSDK")
    }
    // 地图组件库
    implementation("com.tencent.map:sdk-utilities:1.0.10")

    // ZXing 二维码生成与扫描依赖
    implementation("com.google.zxing:core:3.5.0")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    // JWT library for token generation
    implementation("io.jsonwebtoken:jjwt-api:0.12.3")
    implementation("io.jsonwebtoken:jjwt-impl:0.12.3")
    implementation("io.jsonwebtoken:jjwt-jackson:0.12.3")
    implementation(libs.markwon)
    implementation(libs.markwon.ext.strikethrough)
    implementation(libs.markwon.ext.tables)
    implementation(files("libs\\libapshare.jar"))

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    api("com.alipay.sdk:alipaysdk-android:+@aar")
}