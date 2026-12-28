import java.util.zip.ZipFile

plugins {
    `java-library`
    `maven-publish`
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

// The release workflow stages the artifacts here; JReleaser signs and uploads them to Maven Central.
publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "mermaid4j"
            from(components["java"])
            pom {
                name = "mermaid4j"
                description = project.description
                url = "https://github.com/K4mD4m/mermaid4j"
                inceptionYear = "2026"
                licenses {
                    license {
                        name = "Apache-2.0"
                        url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                    }
                }
                developers {
                    developer {
                        id = "K4mD4m"
                        name = "K4mD4m"
                        url = "https://github.com/K4mD4m"
                    }
                }
                scm {
                    url = "https://github.com/K4mD4m/mermaid4j"
                    connection = "scm:git:https://github.com/K4mD4m/mermaid4j.git"
                    developerConnection = "scm:git:ssh://git@github.com/K4mD4m/mermaid4j.git"
                }
                issueManagement {
                    system = "GitHub"
                    url = "https://github.com/K4mD4m/mermaid4j/issues"
                }
            }
        }
    }
    repositories {
        maven {
            name = "staging"
            url = uri(rootProject.layout.buildDirectory.dir("staging-deploy"))
        }
    }
}
