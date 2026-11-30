import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.net.URL
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val voskModelName = "vosk-model-small-en-us-0.15"
val voskModelUrl = "https://alphacephei.com/vosk/models/$voskModelName.zip"
val generatedVoskAssets = layout.buildDirectory.dir("generated/voskAssets")

android {
    namespace = "com.emo.assistant"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.emo.assistant"
        minSdk = 26
        targetSdk = 35
        versionCode = 30
        versionName = "3.0"
        vectorDrawables.useSupportLibrary = true
        ndk {
            // EMO is optimized for the 64-bit Snapdragon 720G in the OPPO Reno 6 4G.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions { jvmTarget = "17" }

    packaging {
        resources.excludes += setOf(
            "/META-INF/AL2.0",
            "/META-INF/LGPL2.1",
            "/META-INF/DEPENDENCIES"
        )
    }

    sourceSets.getByName("main").assets.srcDir(generatedVoskAssets)
}

val prepareVoskModel = tasks.register("prepareVoskModel") {
    val outputArchive = generatedVoskAssets.map { it.file("$voskModelName.zip") }
    outputs.file(outputArchive)
    doLast {
        val archive = outputArchive.get().asFile
        if (!archive.exists() || archive.length() < 10_000_000L) {
            archive.parentFile.mkdirs()
            val temporary = File(archive.parentFile, "${archive.name}.download")
            logger.lifecycle("Downloading the Apache-2.0 Vosk English mobile model...")
            val connection = URL(voskModelUrl).openConnection().apply {
                connectTimeout = 30_000
                readTimeout = 180_000
                setRequestProperty("User-Agent", "EMO-3.0-Android-Build/1.0")
            }
            BufferedInputStream(connection.getInputStream()).use { input ->
                BufferedOutputStream(temporary.outputStream()).use { output -> input.copyTo(output) }
            }
            require(temporary.length() >= 10_000_000L) { "Vosk model download is unexpectedly small." }
            ZipFile(temporary).use { zip ->
                val requiredEntries = listOf(
                    "$voskModelName/am/final.mdl",
                    "$voskModelName/conf/mfcc.conf",
                    "$voskModelName/graph/HCLG.fst"
                )
                requiredEntries.forEach { entry ->
                    require(zip.getEntry(entry) != null) { "Vosk model archive is missing $entry" }
                }
                // Read every entry once so ZIP CRC checks catch truncated/corrupt downloads.
                val buffer = ByteArray(64 * 1024)
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (!entry.isDirectory) zip.getInputStream(entry).use { stream ->
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                        }
                    }
                }
            }
            if (archive.exists()) archive.delete()
            check(temporary.renameTo(archive)) { "Could not move validated Vosk model archive into generated assets." }
        }
        logger.lifecycle("Validated Vosk model asset: ${archive.length()} bytes")
    }
}

tasks.named("preBuild").configure { dependsOn(prepareVoskModel) }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.kotlinx.coroutines.android)

    // Explicit @aar notation is required so Gradle packages Vosk/JNA native libraries.
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation(libs.litertlm.android)
}
