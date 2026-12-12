import java.util.Base64
import java.io.ByteArrayInputStream
import java.io.File
import java.awt.AlphaComposite
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mas.alsalah"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mas.alsalah"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "3.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val releaseKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
    signingConfigs {
        if (!releaseKeystorePath.isNullOrBlank()) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }
    System.getenv("STABLE_DEBUG_KEYSTORE")?.takeIf { it.isNotBlank() }?.let { ks ->
        signingConfigs.getByName("debug").apply {
            storeFile = file(ks)
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (!releaseKeystorePath.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}



// The launcher icon is the artwork the owner chose: one image, kept whole.
// Legacy icons use it full bleed; the adaptive icon puts the same image on the
// background layer, so a launcher mask crops the frame and never the lettering.
val generateAlSalahLauncherIcons by tasks.registering {
    val artAsset = layout.projectDirectory.file("src/main/icon/app_icon.png.b64")
    inputs.file(artAsset)
    outputs.dir(layout.projectDirectory.dir("src/main/res/mipmap-xxxhdpi"))
    outputs.dir(layout.projectDirectory.dir("src/main/res/drawable-nodpi"))
    doLast {
        fun decode(file: File): BufferedImage {
            val encoded = file.readText().filterNot { it.isWhitespace() }
            val bytes = Base64.getDecoder().decode(encoded)
            return ImageIO.read(ByteArrayInputStream(bytes))
                ?: error("launcher artwork asset is not a valid image: " + file.name)
        }

        fun scaled(source: BufferedImage, size: Int): BufferedImage {
            val out = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
            val graphics = out.createGraphics()
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            graphics.drawImage(source, 0, 0, size, size, null)
            graphics.dispose()
            return out
        }

        fun circular(source: BufferedImage): BufferedImage {
            val size = source.width
            val out = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
            val graphics = out.createGraphics()
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            graphics.drawImage(source, 0, 0, null)
            graphics.composite = AlphaComposite.getInstance(AlphaComposite.DST_IN)
            graphics.fillOval(0, 0, size, size)
            graphics.dispose()
            return out
        }

        val art = decode(artAsset.asFile)
        val densities = mapOf(
            "mipmap-mdpi" to 48,
            "mipmap-hdpi" to 72,
            "mipmap-xhdpi" to 96,
            "mipmap-xxhdpi" to 144,
            "mipmap-xxxhdpi" to 192
        )
        densities.forEach { (folder, size) ->
            val dir = layout.projectDirectory.dir("src/main/res/$folder").asFile
            dir.mkdirs()
            val square = scaled(art, size)
            ImageIO.write(square, "png", File(dir, "ic_launcher.png"))
            ImageIO.write(circular(square), "png", File(dir, "ic_launcher_round.png"))
        }

        val adaptiveDir = layout.projectDirectory.dir("src/main/res/drawable-nodpi").asFile
        adaptiveDir.mkdirs()
        // Adaptive background is the full artwork at 108dp x 432px; the mask crops it.
        ImageIO.write(scaled(art, 432), "png", File(adaptiveDir, "ic_launcher_background.png"))
        // Notification large icon and the in-app splash mark.
        ImageIO.write(scaled(art, 432), "png", File(adaptiveDir, "ic_launcher_art.png"))
        ImageIO.write(scaled(art, 512), "png", File(adaptiveDir, "logo_full.png"))
    }
}

// Restore the verified bundled Adhan recording used by the prayer-time playback service.
val downloadVerifiedAdhan by tasks.registering {
    val adhanFile = layout.projectDirectory.file("src/main/res/raw/beautiful_adhan.ogg").asFile
    outputs.file(adhanFile)
    doLast {
        adhanFile.parentFile.mkdirs()
        val sourceUrl = "https://upload.wikimedia.org/wikipedia/commons/b/b0/Beautiful_adhan.ogg"
        val connection = URL(sourceUrl).openConnection().apply {
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; AL-SALAH-Android/2.0)")
            setRequestProperty("Referer", "https://commons.wikimedia.org/")
            setRequestProperty("Accept", "audio/ogg,application/ogg,*/*")
        }
        connection.getInputStream().use { input -> adhanFile.outputStream().use { output -> input.copyTo(output) } }
        val actualSha1 = MessageDigest.getInstance("SHA-1").digest(adhanFile.readBytes()).joinToString("") { "%02x".format(it) }
        check(actualSha1 == "a1fa4fd942401922c5c3301816384aae86956522") { "Downloaded Adhan audio checksum did not match verified CC0 source" }
    }
}

// The Quran section ships the Tanzil Uthmani text (for offline search and the
// index) only. The 604 Madinah Mushaf page images are downloaded once on demand
// from the public upstream archive and stored in app storage, so the APK stays small.
val fetchQuranAssets by tasks.registering {
    val assetsDir = layout.projectDirectory.dir("src/main/assets/quran").asFile
    outputs.dir(assetsDir)
    doLast {
        assetsDir.mkdirs()
        val textFile = File(assetsDir, "quran_uthmani.txt")
        if (!textFile.exists() || textFile.length() < 1000000L) {
            val source = "https://tanzil.net/pub/download/index.php?quranType=uthmani&outType=txt-2&agree=true"
            val connection = URL(source).openConnection().apply {
                connectTimeout = 20000
                readTimeout = 120000
                setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; AL-SALAH-Android/3.2)")
            }
            connection.getInputStream().use { input -> textFile.outputStream().use { output -> input.copyTo(output) } }
            check(textFile.length() > 1000000L) { "Tanzil Quran text download failed" }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(generateAlSalahLauncherIcons, downloadVerifiedAdhan, fetchQuranAssets)
}
