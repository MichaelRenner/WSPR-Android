plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "de.dd0ul.wspr"
    compileSdk = 35
    defaultConfig { applicationId = "de.dd0ul.wspr"; minSdk = 29; targetSdk = 35; versionCode = 30; versionName = "0.1.11" }
    sourceSets.getByName("main").assets.srcDir(rootProject.file("docs"))
    sourceSets.getByName("main").jniLibs.srcDir(layout.buildDirectory.dir("generated/wsprdJniLibs"))
    packaging { jniLibs { useLegacyPackaging = true } }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
dependencies {
    implementation("com.github.mik3y:usb-serial-for-android:3.9.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    testImplementation("junit:junit:4.13.2")
}
