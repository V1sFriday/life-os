import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}
val localSigning = Properties().apply {
    rootProject.file("signing.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val hasReleaseSigning = listOf("storeFile","storePassword","keyAlias","keyPassword").all { localSigning.getProperty(it) != null }
val previewBuild = providers.gradleProperty("lifeos.preview").orElse("false").get().toBoolean()
val updateUrl = if(previewBuild) "" else providers.gradleProperty("lifeos.updateUrl").orElse("").get()
require(updateUrl.isEmpty() || (updateUrl.startsWith("https://") && !updateUrl.contains('"') && !updateUrl.contains('\\') && !updateUrl.contains('\n'))) { "lifeos.updateUrl must be an HTTPS URL" }
android {
    namespace = "cn.lifeos.app"
    compileSdk = 37
    defaultConfig {
        applicationId = "cn.lifeos.app"
        minSdk = 26
        targetSdk = 37
        versionCode = providers.gradleProperty("lifeos.versionCode").orElse("6").get().toInt()
        versionName = providers.gradleProperty("lifeos.versionName").orElse("0.1.5").get()
        buildConfigField("String","DEFAULT_UPDATE_URL","\"$updateUrl\"")
        buildConfigField("boolean","IS_PREVIEW",previewBuild.toString())
        manifestPlaceholders["appLabel"] = if(previewBuild) "LIFE OS 预览" else "LIFE OS"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
    testBuildType = providers.gradleProperty("lifeos.testBuildType").orElse("debug").get()
    providers.gradleProperty("lifeos.updateFixtures").orNull?.let {
        sourceSets.getByName("androidTest").assets.srcDir(it)
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    signingConfigs {
        if (hasReleaseSigning) create("personal") {
            storeFile = rootProject.file(localSigning.getProperty("storeFile"))
            storePassword = localSigning.getProperty("storePassword")
            keyAlias = localSigning.getProperty("keyAlias")
            keyPassword = localSigning.getProperty("keyPassword")
        }
    }
    buildTypes {
        debug {
            if(previewBuild) { applicationIdSuffix = ".preview"; versionNameSuffix = "-preview" }
        }
        release { isMinifyEnabled = false; if(hasReleaseSigning) signingConfig = signingConfigs.getByName("personal") }
    }
}
tasks.matching { it.name == "packageRelease" }.configureEach {
    doFirst {
        check(!previewBuild) { "Preview builds must use assembleDebug, not a distribution release." }
        check(hasReleaseSigning) { "Release signing requires your private signing.properties and original keystore. See docs/releasing.md." }
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.08.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
