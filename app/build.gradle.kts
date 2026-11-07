import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}
val cloud = Properties().apply {
    rootProject.file("cloud.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun cfg(key: String, fallback: String = "") = "\"${cloud.getProperty(key, fallback).replace("\\", "\\\\").replace("\"", "\\\"")}\""
val validateCloudConfig by tasks.registering {
    group = "verification"
    description = "Require real Firebase and Google OAuth configuration for cloud builds."
    doLast {
        val missing = listOf("projectId", "appId", "apiKey", "googleClientId")
            .filter { cloud.getProperty(it).isNullOrBlank() }
        check(missing.isEmpty()) {
            "Missing cloud.properties values: ${missing.joinToString()}. Run scripts/setup-firebase.ps1; see docs/FIREBASE_SETUP_TH.md."
        }
        check(!cloud.getProperty("projectId").startsWith("demo-")) { "Cloud builds cannot use a demo project." }
        check(Regex("1:[0-9]+:android:[a-zA-Z0-9]+").matches(cloud.getProperty("appId"))) { "Expected a Firebase Android app ID." }
        check(cloud.getProperty("googleClientId").endsWith(".apps.googleusercontent.com")) { "Expected a Google Web OAuth client ID." }
    }
}
tasks.configureEach {
    if (name.startsWith("preCloud") && name.endsWith("Build")) dependsOn(validateCloudConfig)
    // Migration tests must package the schema exported by this build, not the previous schema file.
    if (name.startsWith("merge") && name.endsWith("AndroidTestAssets"))
        dependsOn("ksp${name.removePrefix("merge").removeSuffix("AndroidTestAssets")}Kotlin")
}
android {
    namespace = "com.sosapppro"
    compileSdk = 36
    defaultConfig {
        applicationId = "th.ac.rmutt.sosapppro"
        minSdk = 26
        targetSdk = 36
        versionCode = 25
        versionName = "0.10.12"
        resValue("string", "app_name", "SOSAppPro")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    flavorDimensions += "backend"
    productFlavors {
        create("emulator") {
            dimension = "backend"
            applicationIdSuffix = ".emulator"
            resValue("string", "app_name", "SOSAppPro Test")
            buildConfigField("String", "CLOUD_MODE", "\"EMULATOR\"")
        }
        create("cloud") {
            // One user-facing app: local storage and Nearby work without Internet;
            // Firebase adds online features when a connection/account is available.
            isDefault = true
            dimension = "backend"
            buildConfigField("String", "CLOUD_MODE", "\"CLOUD\"")
        }
    }
    defaultConfig {
        buildConfigField("String", "FIREBASE_PROJECT_ID", cfg("projectId"))
        buildConfigField("String", "FIREBASE_APP_ID", cfg("appId"))
        buildConfigField("String", "FIREBASE_API_KEY", cfg("apiKey"))
        buildConfigField("String", "GOOGLE_CLIENT_ID", cfg("googleClientId"))
        buildConfigField("String", "EMULATOR_HOST", cfg("emulatorHost", "10.0.2.2"))
        buildConfigField("String", "STORAGE_BUCKET", cfg("storageBucket"))
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    testOptions { animationsDisabled = true }
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation("org.maplibre.gl:android-sdk-opengl:13.7.1")
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("androidx.media3:media3-transformer:1.9.3")
    implementation("androidx.media3:media3-effect:1.9.3")
    implementation("androidx.media3:media3-exoplayer:1.9.3")
    implementation("androidx.media3:media3-ui:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-storage")
    implementation("com.google.firebase:firebase-messaging")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.google.android.gms:play-services-nearby:19.3.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.room:room-testing:2.8.5")
    androidTestImplementation("androidx.work:work-testing:2.10.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.02.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
