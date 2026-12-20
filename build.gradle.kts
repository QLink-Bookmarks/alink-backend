import com.diffplug.spotless.LineEnding
import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.file.DuplicatesStrategy

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(ktorLibs.plugins.ktor)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.spotless)
    jacoco
}

group = "com.arcalinki"
version = "1.0.0-SNAPSHOT"

application {
    mainClass = "io.ktor.server.netty.EngineMain"
}

kotlin {
    jvmToolchain(21)
}

spotless {
    lineEndings = LineEnding.UNIX

    val ktlintOptions =
        mapOf(
            "ktlint_code_style" to "ktlint_official",
            "ktlint_chain_method_rule_force_multiline_when_chain_operator_count_greater_or_equal_than" to "2",
            "max_line_length" to "120",
        )

    kotlin {
        target("src/**/*.kt")
        trimTrailingWhitespace()
        leadingTabsToSpaces(4)
        endWithNewline()
        ktlint().editorConfigOverride(ktlintOptions)
    }

    kotlinGradle {
        target("*.gradle.kts", "**/*.gradle.kts")
        trimTrailingWhitespace()
        leadingTabsToSpaces(4)
        endWithNewline()
        ktlint().editorConfigOverride(ktlintOptions)
    }

    format("misc") {
        target(
            "*.md",
            "*.yml",
            "*.yaml",
            "*.sql",
            "src/**/*.sql",
            "src/**/*.yaml",
            "gradle/**/*.toml",
        )
        trimTrailingWhitespace()
        leadingTabsToSpaces(4)
        endWithNewline()
    }
}

val jacocoCoverageClassDirectories =
    files(
        layout.buildDirectory
            .dir("classes/kotlin/main")
            .map {
                fileTree(it) {
                    include("**/domain/**", "**/service/**")
                }
            },
    )

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    classDirectories.setFrom(jacocoCoverageClassDirectories)

    reports {
        html.required
            .set(true)
        xml.required
            .set(true)
        html.outputLocation
            .set(
                layout.buildDirectory
                    .dir("jacocoReports/jacoco.html"),
            )
        xml.outputLocation
            .set(
                layout.buildDirectory
                    .file("jacocoReports/jacoco.xml"),
            )
    }
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    classDirectories.setFrom(jacocoCoverageClassDirectories)

    violationRules {
        rule {
            element = "CLASS"

            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.5".toBigDecimal()
            }

            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "0.5".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

tasks.withType<ShadowJar> {
    isZip64 = true
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
}

dependencies {
    // Code
    implementation(ktorLibs.server.core)
    implementation(ktorLibs.server.config.yaml)
    implementation(ktorLibs.server.netty)

    // Http
    implementation(libs.anthropic.java)
    implementation(ktorLibs.serialization.kotlinx.json)
    implementation(ktorLibs.server.compression)
    implementation(ktorLibs.server.contentNegotiation)
    implementation(ktorLibs.server.cors)
    implementation(ktorLibs.server.defaultHeaders)
    implementation(ktorLibs.server.requestValidation)
    implementation(ktorLibs.server.resources)
    implementation(ktorLibs.server.statusPages)
    implementation(ktorLibs.client.core)
    implementation(ktorLibs.client.contentNegotiation)
    implementation(libs.ktor.client.cio)
    implementation(libs.firebase.admin)
    implementation(libs.expo.server.sdk)
    implementation(libs.openai.java)
    implementation(libs.google.genai)
    implementation(libs.okhttp)

    // Storage
    implementation(libs.aws.s3)
    implementation(libs.aws.lambda)
    implementation(libs.imageio.webp)

    // Auth
    implementation(ktorLibs.server.auth)
    implementation(ktorLibs.server.auth.jwt)
    implementation(ktorLibs.server.csrf)

    // DI
    implementation(libs.koin.ktor)
    implementation(libs.koin.loggerSlf4j)

    // Persistence
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.java.time)
    implementation(libs.postgresql)
    implementation(libs.hikaricp)

    // Migration
    implementation(libs.flyway.core)
    implementation(libs.flyway.database.postgresql)

    // Monitoring
    implementation(ktorLibs.server.callLogging)
    implementation(ktorLibs.server.metrics.micrometer)
    implementation(libs.logback.classic)
    implementation(libs.kotlinx.coroutines.slf4j)
    implementation(libs.micrometer.registryPrometheus)

    // Documentation
    implementation(libs.ktor.openapi)
    implementation(libs.ktor.swagger.ui)
    implementation(libs.ktor.redoc)
    implementation(libs.schema.kenerator.core)
    implementation(libs.schema.kenerator.serialization)
    implementation(libs.schema.kenerator.swagger)

    // Test
    testImplementation(kotlin("test"))
    testImplementation(libs.kotest.assertions.core)
    testImplementation(libs.kotest.runner.junit5)
    testImplementation(ktorLibs.server.testHost)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.localstack)
    testImplementation(libs.datafaker)
}
