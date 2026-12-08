import java.time.Year
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Version AAAA.NNN + suffixe (b = bêta), lue dans version.properties.
val versionFile = file("version.properties")
val versionProps = Properties().apply { versionFile.inputStream().use { load(it) } }
val vYear = versionProps.getProperty("year").trim().toInt()
val vBuild = versionProps.getProperty("build").trim().toInt()
val vSuffix = versionProps.getProperty("suffix", "").trim()

// Clé d'envoi Play Store : identifiants dans keystore.properties (hors git).
val keystoreFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) }
}

android {
    namespace = "fr.aurelien.geopose"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "fr.aurelien.geopose"
        minSdk = 24
        targetSdk = 37
        versionCode = vYear * 1000 + vBuild // ex. 2026001 : toujours croissant, même au changement d'année
        versionName = String.format("%d.%03d%s", vYear, vBuild, vSuffix)

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreFile.exists()) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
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
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.osmdroid.android)
    implementation(libs.osmdroid.mapsforge)
    implementation(libs.androidx.exifinterface)
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
/** Passe à la version suivante : n° + 1, ou nouvelle année → n° 001. */
tasks.register("bumpVersion") {
    val f = versionFile
    doLast {
        val p = Properties().apply { f.inputStream().use { load(it) } }
        val year = p.getProperty("year").trim().toInt()
        val build = p.getProperty("build").trim().toInt()
        val now: Int = Year.now().value
        val ny: Int = if (now != year) now else year
        val nb: Int = if (now != year) 1 else build + 1
        val text = f.readText()
            .replace(Regex("""(?m)^year=.*$"""), "year=$ny")
            .replace(Regex("""(?m)^build=.*$"""), "build=$nb")
        f.writeText(text)
        println("Version : " + String.format("%d.%03d%s", ny, nb, p.getProperty("suffix", "").trim()))
    }
}
