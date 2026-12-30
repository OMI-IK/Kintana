import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Optional Cloudflare Worker proxy URL (no Groq API key ever enters the APK).
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}
val groqProxyUrl: String = (project.findProperty("groqProxyUrl") as String?)
    ?.takeIf { it.isNotBlank() }
    ?: localProperties.getProperty("groq.proxy.url")
    ?: System.getenv("GROQ_PROXY_URL")
    ?: ""

// Keep Firebase configuration local; debug/tests also work without a project.
val firebaseConfigFile = layout.projectDirectory.file("google-services.json").asFile
if (firebaseConfigFile.isFile) apply(plugin = "com.google.gms.google-services")

// Allows the CI workflow to derive the version from a release tag (vX.Y.Z).
val versionNameOverride: String? = (project.findProperty("versionNameOverride") as String?)
    ?.takeIf { it.isNotBlank() }
val versionCodeOverride: Int? = (project.findProperty("versionCodeOverride") as String?)
    ?.toIntOrNull()

// No private signing material belongs in Git. No variables means unsigned review APK.
val releaseStoreFile = providers.environmentVariable("KINTANA_RELEASE_STORE_FILE").orNull
val releaseStorePassword = providers.environmentVariable("KINTANA_RELEASE_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("KINTANA_RELEASE_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("KINTANA_RELEASE_KEY_PASSWORD").orNull
val releaseSigningValues = listOf(releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
val releaseSigningConfigured = releaseSigningValues.all { !it.isNullOrBlank() }
check(releaseSigningValues.none { it != null } || releaseSigningConfigured) {
    "Signature release incomplète : fournir les quatre variables KINTANA_RELEASE_STORE_FILE, " +
        "KINTANA_RELEASE_STORE_PASSWORD, KINTANA_RELEASE_KEY_ALIAS et KINTANA_RELEASE_KEY_PASSWORD."
}

android {
    namespace = "com.omik.myapplication"
    compileSdk {
        version = release(37)
    }
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.omik.myapplication"
        minSdk = 26
        targetSdk = 37
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
        // Build17 is the source baseline; this candidate must be able to update it.
        versionCode = versionCodeOverride ?: 10424
        versionName = versionNameOverride ?: "1.4.24"

        buildConfigField("String", "GROQ_PROXY_URL", "\"${groqProxyUrl.trim()}\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("privateRelease") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isDebuggable = false
            isJniDebuggable = false
            if (releaseSigningConfigured) signingConfig = signingConfigs.getByName("privateRelease")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

val verifyReleaseConfiguration = tasks.register("verifyReleaseConfiguration") {
    group = "verification"
    description = "Reject a production candidate without its local Firebase configuration."
    // Capture a serializable value, not the script/File property, in the task action.
    val configurationPresent = firebaseConfigFile.isFile
    inputs.property("firebaseConfigurationPresent", configurationPresent)
    doLast {
        check(configurationPresent) {
            "La build release exige app/google-services.json téléchargé depuis Firebase KINTANA, hors Git."
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(verifyReleaseConfiguration)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // KINTANA identity (Firebase Auth) and optional Firestore sync are user-triggered flows.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.kotlinx.coroutines.android)

    // Vérification périodique des mises à jour publiées sur GitHub Releases.
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Media3
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.ui)
    implementation(libs.media3.extractor)

    // La reprise vidéo a sa propre base Room; la base musicale existante reste intacte.
    implementation("androidx.room:room-runtime:2.7.2")
    annotationProcessor("androidx.room:room-compiler:2.7.2")
    implementation("androidx.navigation:navigation-compose:2.9.0")

    // Images
    implementation(libs.coil.compose)

    // Écriture des tags audio (copie de travail, jamais de conversion)
    implementation(libs.jaudiotagger)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
