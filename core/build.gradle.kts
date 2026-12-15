import java.util.zip.ZipFile

plugins {
    `java-library`
}

description = "Render Mermaid diagrams to SVG/PNG in pure Java."

base {
    archivesName = "mermaid4j"
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
    withSourcesJar()
    withJavadocJar()
}

dependencyLocking {
    lockAllConfigurations()
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<JavaCompile>().configureEach {
    // Built with JDK 21, runs on Java 17 and newer.
    options.release = 17
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "io.github.k4md4m.mermaid4j")
    }
}

// The Apache License requires LICENSE and NOTICE in every distributed archive.
tasks.withType<Jar>().configureEach {
    from(rootProject.files("LICENSE", "NOTICE")) {
        into("META-INF")
    }
}

val verifyJarLegalFiles by tasks.registering {
    group = "verification"
    description = "Checks that the published jars contain META-INF/LICENSE and META-INF/NOTICE."
    val jars = files(tasks.jar, tasks.named("sourcesJar"), tasks.named("javadocJar"))
    inputs.files(jars)
    doLast {
        jars.forEach { jar ->
            ZipFile(jar).use { zip ->
                listOf("META-INF/LICENSE", "META-INF/NOTICE").forEach { entry ->
                    require(zip.getEntry(entry) != null) { "$entry is missing from ${jar.name}" }
                }
            }
        }
    }
}

tasks.check {
    dependsOn(verifyJarLegalFiles)
}

tasks.javadoc {
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        addBooleanOption("Xdoclint:all", true)
        addBooleanOption("Werror", true)
    }
}

tasks.test {
    useJUnitPlatform()
    systemProperty("java.awt.headless", "true")
}
