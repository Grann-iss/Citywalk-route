import java.util.Properties
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.testing.Test

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val local = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}
val amapKey = (local.getProperty("AMAP_KEY") ?: System.getenv("AMAP_ANDROID_KEY") ?: "").trim()

android {
    namespace = "com.citywalk.app"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.citywalk.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["AMAP_KEY"] = amapKey
    }
    buildFeatures { compose = true; buildConfig = true }
    defaultConfig { buildConfigField("boolean", "AMAP_KEY_CONFIGURED", amapKey.isNotEmpty().toString()) }
    buildTypes {
        getByName("debug") { buildConfigField("boolean", "DIAGNOSTICS_ENABLED", "true") }
        getByName("release") { buildConfigField("boolean", "DIAGNOSTICS_ENABLED", "false") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { jniLibs { useLegacyPackaging = true } }
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    // Room migration testing uses serialization-json 1.8.1; keep core aligned
    // across the app and androidTest runtime classpaths.
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    ksp("androidx.room:room-compiler:2.8.5")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.room:room-testing:2.8.5")
    implementation(fileTree("libs") { include("*.jar") })
}

// Explicit JVM runner for the pure rules. AGP's testDebugUnitTest worker fails to
// load classes from this Windows project path even though compilation succeeds.
tasks.register<JavaExec>("runCitywalkJvmTests") {
    dependsOn("compileDebugUnitTestJavaWithJavac", "bundleDebugClassesToRuntimeJar")
    doFirst { classpath = tasks.withType<Test>().single { it.name == "testDebugUnitTest" }.classpath }
    mainClass.set("org.junit.runner.JUnitCore")
    args("com.citywalk.app.diagnostics.MotionWindowsTest",
         "com.citywalk.app.domain.TrackTimestampDiagnosticsTest",
         "com.citywalk.app.domain.MotionStateEstimatorTest",
         "com.citywalk.app.domain.ShadowTrackProcessorTest",
         "com.citywalk.app.domain.TrackReplayTest",
         "com.citywalk.app.domain.TrackReplayC2Test",
         "com.citywalk.app.domain.TrackReplayC3Test",
         "com.citywalk.app.core.map.RouteGeometryTest", "com.citywalk.app.domain.LiveTrackFilterTest")
}

tasks.register<JavaExec>("runCitywalkReplay") {
    dependsOn("compileDebugUnitTestJavaWithJavac", "bundleDebugClassesToRuntimeJar")
    doFirst { classpath = tasks.withType<Test>().single { it.name == "testDebugUnitTest" }.classpath }
    mainClass.set("com.citywalk.app.replay.ReplayDiagnosticZip")
    args(listOf("diagnosticZip", "replayFromMs", "replayToMs", "replayRawMode", "replayEdgeCsv")
        .map { project.findProperty(it)?.toString().orEmpty() })
}



