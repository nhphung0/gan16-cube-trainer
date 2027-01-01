plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}
android {
    namespace = "vn.cubeflow"
    compileSdk = 35
    defaultConfig {
        applicationId = "vn.cubeflow"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("CF_CODE")?.toInt() ?: 1
        versionName = System.getenv("CF_VERSION") ?: "0.1.0"
        val owner = System.getenv("CF_OWNER") ?: "<GITHUB_OWNER>"
        val repo = System.getenv("CF_REPO") ?: "<GITHUB_REPO>"
        buildConfigField("String", "GITHUB_OWNER", "\"$owner\"")
        buildConfigField("String", "GITHUB_REPO", "\"$repo\"")
    }
    // Both UI languages must remain available offline when switching inside the app.
    bundle { language { enableSplit = false } }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    val keystore = System.getenv("KEYSTORE_PATH")
    if (keystore != null) signingConfigs.create("release") {
        storeFile = file(keystore)
        storePassword = System.getenv("KEYSTORE_PASSWORD")
        keyAlias = System.getenv("KEY_ALIAS")
        keyPassword = System.getenv("KEY_PASSWORD")
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all {
        it.systemProperty("cubeflow.root", rootDir.absolutePath)
        it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
        it.maxHeapSize = "768m"
    }
}
kotlin { jvmToolchain(17) }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    // Keep transitive upgrades inside the compileSdk 35 / AGP 8.9 toolchain.
    implementation(platform("androidx.compose:compose-bom"))
    constraints {
        implementation("androidx.compose:compose-bom") {
            version { strictly("2026.02.01") }
            because("Compose BOM 2026.12.00 requires SDK 37.1 and AGP 9.1")
        }
    }
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose") {
        version { strictly("1.10.1") }
        because("Activity 1.11 and newer require at least SDK 36")
    }
    for (module in listOf("lifecycle-runtime-compose", "lifecycle-viewmodel-compose")) {
        implementation("androidx.lifecycle:$module") {
            version { strictly("2.10.0") }
            because("Lifecycle 2.11 requires SDK 37 and AGP 9.1")
        }
    }
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
