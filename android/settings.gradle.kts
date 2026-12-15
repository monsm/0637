pluginManagement {
    repositories {
        google()
        // See the note in dependencyResolutionManagement: Central's own host
        // rate-limits the runner, and the plugin artifacts come through the
        // same resolution path.
        maven {
            name = "MavenCentralGoogleMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Maven Central's own host answers 429 (Too Many Requests) to the
        // GitHub runner's shared IP often enough to red a build that has
        // nothing wrong with it: run 49438272262 failed to resolve junit and
        // org.json for that reason alone. Google's read-only mirror of
        // Central serves the same artifacts, from a host that does not rate
        // limit the runner, so it goes first; Central itself stays as the
        // fallback for anything the mirror does not carry.
        maven {
            name = "MavenCentralGoogleMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        mavenCentral()
    }
}

rootProject.name = "Duck"
include(":app")
