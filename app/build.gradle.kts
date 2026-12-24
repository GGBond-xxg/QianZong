import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.qianzong.app"
    compileSdk = 37
    compileSdkMinor = 2
    defaultConfig {
        applicationId = "com.qianzong.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 38
        versionName = "1.0.10"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    val releaseSigningFile=rootProject.file("signing.properties")
    if(releaseSigningFile.exists()) {
        val signing=Properties().apply {releaseSigningFile.inputStream().use {load(it)}}
        signingConfigs.create("distribution") {
            storeFile=rootProject.file(signing.getProperty("storeFile"))
            storePassword=signing.getProperty("storePassword")
            keyAlias=signing.getProperty("keyAlias")
            keyPassword=signing.getProperty("keyPassword")
        }
    }
    buildTypes { release {
        isMinifyEnabled = false
        if(releaseSigningFile.exists()) signingConfig=signingConfigs.getByName("distribution")
    } }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("org.jetbrains.compose.ui:ui:1.13.0-rc01")
    implementation("org.jetbrains.compose.foundation:foundation:1.13.0-rc01")
    implementation("org.jetbrains.compose.material3:material3:1.12.0-alpha03")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    // Match the color-utilities engine used by MIUIX to avoid binary API conflicts.
    implementation("com.materialkolor:material-kolor-material3:6.0.0")
    val miuixVersion = "0.9.5-rc03"
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:$miuixVersion")
    // Backdrop is vendored from the BondMail reference; compatibility edits are in THIRD_PARTY_NOTICES.
    implementation("io.coil-kt:coil-compose:2.7.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    // Android 17 removed InputManager.getInstance used by older Espresso versions.
    androidTestImplementation("androidx.test.espresso:espresso-core:3.8.0-alpha04")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.13.0-rc01")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.13.0-rc01")
}
val buildRust by tasks.registering(Exec::class) {
    workingDir(rootDir)
    commandLine("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", "scripts/build-native.ps1")
    inputs.dir(rootProject.file("native/src"))
    inputs.file(rootProject.file("native/bridge.cpp"))
    inputs.file(rootProject.file("native/Cargo.toml"))
    inputs.file(rootProject.file("scripts/build-native.ps1"))
    outputs.dir(file("src/main/jniLibs"))
}
tasks.named("preBuild").configure { dependsOn(buildRust) }

tasks.withType<Test>().configureEach {
    // JDK 21 defaults to UTF-8, including Gradle worker argument files in Unicode paths.
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
}
tasks.register<Copy>("exportDebugApk") {
    dependsOn("assembleDebug")
    from(layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"))
    into(rootProject.file("dist"))
    rename { "qianzong-${android.defaultConfig.versionName}-debug.apk" }
}
tasks.register<Copy>("exportAndroidTestApk") {
    dependsOn("assembleDebugAndroidTest")
    from(layout.buildDirectory.file("outputs/apk/androidTest/debug/app-debug-androidTest.apk"))
    into(rootProject.file("dist"))
    rename { "qianzong-${android.defaultConfig.versionName}-androidTest.apk" }
}
tasks.register<Copy>("exportReleaseApk") {
    dependsOn("assembleRelease")
    doFirst {check(rootProject.file("signing.properties").exists()) {"Configure local signing.properties before publishing."}}
    from(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
    into(rootProject.file("dist"))
    rename {"qianzong-${android.defaultConfig.versionName}.apk"}
}
