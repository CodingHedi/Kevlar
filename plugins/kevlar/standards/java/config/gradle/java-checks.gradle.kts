// Copy to buildSrc/src/main/kotlin/java-checks.gradle.kts, then add `id("java-checks")` to the
// plugins of each Java module. build.md explains each check, and what to adapt.
import com.diffplug.spotless.LineEnding
import net.ltgt.gradle.errorprone.errorprone
import net.ltgt.gradle.nullaway.nullaway

plugins {
    java
    id("com.diffplug.spotless")
    id("net.ltgt.errorprone")
    id("net.ltgt.nullaway")
}

dependencies {
    errorprone("com.google.errorprone:error_prone_core:2.54.0")
    errorprone("com.uber.nullaway:nullaway:0.14.4")
    implementation("org.jspecify:jspecify:1.0.1")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
}

nullaway {
    onlyNullMarked = true
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.errorprone {
        disableWarningsInGeneratedCode = true
        nullaway { error() }
    }
}

tasks.compileTestJava {
    // Tests pass null on purpose, and frameworks fill their fields.
    options.errorprone.nullaway { disable() }
}

spotless {
    // Checks only the files that differ from this branch.
    ratchetFrom("origin/main")
    // Without this, a file with LF fails on Windows if the project has no .gitattributes.
    lineEndings = LineEnding.PRESERVE
    java {
        googleJavaFormat("2.0.0").aosp()
    }
}
