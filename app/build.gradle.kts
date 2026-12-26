import org.gradle.kotlin.dsl.implementation

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}



android {
    namespace = "com.example.gramofonapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.gramofonapp"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-alpha"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
            versionNameSuffix = "-alpha"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        viewBinding = true
        compose = true
    }
    androidResources {
        noCompress += "tflite"
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.fragment.ktx)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.cardview)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.ui.compose)
    implementation(libs.androidx.viewpager2)
    implementation(libs.google.material)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.androidx.media3.session)
    implementation(libs.retrofit)
    implementation(libs.converter.gson)
    implementation(libs.androidx.ui)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.media3:media3-datasource-okhttp:1.3.0")

    implementation(platform("androidx.compose:compose-bom:2024.02.00"))

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")

    implementation("androidx.compose.material:material-icons-extended:1.6.0")

    // Coil для загрузки картинок
    implementation("io.coil-kt:coil:2.6.0")         // Базовый движок (для ImageLoader и Fetcher)
    implementation("io.coil-kt:coil-compose:2.6.0") // Интеграция с Compose (для AsyncImage)


    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    implementation("io.insert-koin:koin-androidx-compose:3.5.3")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")

    // Paging 3
    val pagingVersion = "3.2.1"
    implementation("androidx.room:room-paging:${roomVersion}")
    implementation("androidx.paging:paging-runtime:${pagingVersion}")
    implementation("androidx.paging:paging-compose:$pagingVersion")

    // TensorFlow Lite для запуска нашей ML-модели
    implementation("com.google.ai.edge.litert:litert:1.4.0")
//    implementation("org.tensorflow:tensorflow-lite-support:0.4.4")
    // TFLite Task Library для обработки текста (Токенизатор)
//    implementation("org.tensorflow:tensorflow-lite-task-text:0.4.4")

    // Palette API для извлечения доминантного цвета из обложек
    implementation("androidx.palette:palette-ktx:1.0.0")

}