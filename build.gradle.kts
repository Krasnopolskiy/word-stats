buildscript {
    dependencies {
        constraints {
            // The Spring Boot plugin brings commons-lang3 3.16 through commons-compress, which Dependabot
            // reports (GHSA-j288-q9x7-2f5v). It only runs during the build, but the fixed version costs nothing.
            classpath("org.apache.commons:commons-lang3:3.22.0")
        }
    }
}

plugins {
    java
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "io.github.krasnopolskiy"

repositories {
    mavenCentral()
}

// Pin every resolved version in gradle.lockfile: builds are reproducible and
// the SCA scan in CI reads the full list of direct and transitive dependencies.
dependencyLocking {
    lockAllConfigurations()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
}

testing {
    suites {
        // Unit tests: no database, no Docker.
        val test = getByName<JvmTestSuite>("test") {
            useJUnitJupiter()
            dependencies {
                implementation("org.springframework.boot:spring-boot-starter-webmvc-test")
            }
        }

        // Integration tests: the whole application against PostgreSQL in Testcontainers.
        register<JvmTestSuite>("integrationTest") {
            useJUnitJupiter()
            dependencies {
                implementation(project())
                implementation("org.springframework.boot:spring-boot-starter-webmvc-test")
                implementation("org.springframework.boot:spring-boot-testcontainers")
                implementation("org.testcontainers:testcontainers-junit-jupiter")
                implementation("org.testcontainers:testcontainers-postgresql")
            }
            targets.all {
                testTask.configure { shouldRunAfter(test) }
            }
        }

        // End-to-end tests: a black box over HTTP at E2E_BASE_URL, no Spring.
        register<JvmTestSuite>("e2eTest") {
            useJUnitJupiter()
            dependencies {
                implementation("tools.jackson.core:jackson-databind")
                implementation("org.assertj:assertj-core")
            }
        }
    }
}

// Integration tests compile against the application's own libraries too (JdbcClient, ...).
configurations["integrationTestImplementation"].extendsFrom(configurations.implementation.get())
configurations["integrationTestRuntimeOnly"].extendsFrom(configurations.runtimeOnly.get())

tasks.named("check") {
    dependsOn(testing.suites.named("integrationTest"))
}

// The e2e suite checks a running deployment, so its result is never up to date.
tasks.named<Test>("e2eTest") {
    outputs.upToDateWhen { false }
}

tasks.withType<JavaCompile> {
    options.release = 21
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-serial,-processing", "-Werror"))
}

tasks.withType<Test> {
    // Mockito's agent extends the boot class path, which turns class data sharing off with a warning.
    jvmArgs("-Xshare:off")
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.bootJar {
    archiveFileName = "word-stats.jar"
}

tasks.register("downloadDependencies") {
    description = "Downloads the libraries that compiling and running the application need."
    val classpaths = files(configurations.compileClasspath, configurations.runtimeClasspath)
    doLast {
        classpaths.files
    }
}
