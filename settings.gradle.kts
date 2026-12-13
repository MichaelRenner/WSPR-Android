pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories {
    google()
    // Resolve the test libraries from Google's Maven Central mirror, not
    // the Central endpoint whose missing JAR responses caused CI failures.
    exclusiveContent {
        forRepository {
            maven("https://maven-central.storage-download.googleapis.com/maven2/") {
                name = "MavenCentralTestMirror"
            }
        }
        filter {
            includeGroup("junit")
            includeGroup("org.hamcrest")
        }
    }
    mavenCentral()
    maven("https://jitpack.io") { content { includeGroup("com.github.mik3y") } }
} }
rootProject.name = "WSPR-Android"
include(":app")
