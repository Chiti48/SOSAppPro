plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.2.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.10" apply false
    id("com.google.devtools.ksp") version "2.2.10-2.0.2" apply false
}

// Optional ASCII build location for JVM tools on Windows checkouts with Thai paths.
allprojects {
    providers.gradleProperty("sosBuildRoot").orNull?.let { root ->
        layout.buildDirectory.set(file("$root/${project.name}"))
    }
}
