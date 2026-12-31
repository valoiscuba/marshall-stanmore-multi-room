import java.text.SimpleDateFormat
import java.util.Date
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.marshall"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.example.marshall"
        minSdk = 29 // Android 10: primera versión que deja a la app unirse a la WiFi del altavoz
        targetSdk = 36
        versionCode = (System.currentTimeMillis() / 60000).toInt()
        versionName = SimpleDateFormat("yyyy-MM-dd HH:mm").format(Date())
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug") // uso propio, no se publica
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    androidResources { noCompress += "pcm" }
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all {
        // MARSHALL_IP=... activa las pruebas con el altavoz real.
        it.outputs.upToDateWhen { false }
        it.testLogging { events("passed", "skipped", "failed"); showStandardStreams = true }
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    testImplementation("junit:junit:4.13.2")
    testImplementation(platform("androidx.compose:compose-bom:2025.02.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.16")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Opcional: con apk.destino=/una/carpeta en local.properties, deja ahí una copia de la APK.
val destino = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}.getProperty("apk.destino")
if (destino != null) {
    val copiarApk = tasks.register<Copy>("copiarApk") {
        dependsOn("packageRelease")
        from(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
        into(destino)
        rename { "marshall.apk" }
    }
    tasks.matching { it.name == "assembleRelease" }.configureEach { finalizedBy(copiarApk) }
}
