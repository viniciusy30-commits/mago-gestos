import java.net.URI

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val run = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 1
android {
    namespace = "com.magogestos.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.magogestos.app"
        minSdk = 24; targetSdk = 34
        versionCode = run; versionName = "1.$run"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    signingConfigs.getByName("debug") {
        storeFile = file("mago.keystore"); storePassword = "magogestos"
        keyAlias = "mago"; keyPassword = "magogestos"
    }
    androidResources { noCompress += "task" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
val baixarModelos by tasks.registering {
    doLast {
        listOf("hand_landmarker", "face_landmarker").forEach { n ->
            val f = file("src/main/assets/$n.task")
            if (!f.exists()) URI("https://storage.googleapis.com/mediapipe-models/$n/$n/float16/1/$n.task")
                .toURL().openStream().use { i -> f.outputStream().use { i.copyTo(it) } }
        }
    }
}
tasks.named("preBuild") { dependsOn(baixarModelos) }
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("com.google.mediapipe:tasks-vision:0.10.14")
}
