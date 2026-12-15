plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "br.com.majeirkn.majeirknai"
    compileSdk = 34

    defaultConfig {
        applicationId = "br.com.majeirkn.majeirknai"
        minSdk = 28          // Android 9.0: alinhado ao runtime Android NDK (API 28)
        targetSdk = 34
        versionCode = 3
        versionName = "0.4.0-dev"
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
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    sourceSets["main"].jniLibs.setSrcDirs(listOf(rootProject.file("build/runtime")))
    if (providers.gradleProperty("offlineModel").isPresent) {
        sourceSets["main"].assets.srcDir(rootProject.file("build/offline"))
    }
    androidResources {
        noCompress += "gguf"
        ignoreAssetsPattern = "arm64-v8a"
    }
    // O pacote nao usa JNI: o llama-server e executado como processo filho.
    packaging {
        jniLibs.useLegacyPackaging = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("com.google.android.material:material:1.12.0")
}

val syncWeb by tasks.registering(Sync::class) {
    from(rootProject.file("../majeirkn/ui"))
    into(layout.buildDirectory.dir("generated/majeirkn/webui"))
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/majeirkn"))
tasks.named("preBuild") {
    dependsOn(syncWeb)
    doFirst {
        check(rootProject.file("build/runtime/arm64-v8a/libllama-server.so").isFile) {
            "Execute bash prepare-runtime.sh antes de compilar."
        }
    }
}
