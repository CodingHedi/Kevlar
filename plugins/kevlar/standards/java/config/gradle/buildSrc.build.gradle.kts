// Copy to buildSrc/build.gradle.kts. Look up the current versions before you copy them.
plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
    mavenCentral()
}

dependencies {
    implementation("com.diffplug.spotless:com.diffplug.spotless.gradle.plugin:8.12.0")
    implementation("net.ltgt.errorprone:net.ltgt.errorprone.gradle.plugin:5.2.0")
    implementation("net.ltgt.nullaway:net.ltgt.nullaway.gradle.plugin:3.3.0")
}
