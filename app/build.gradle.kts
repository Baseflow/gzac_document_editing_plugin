plugins {
    kotlin("jvm") version "2.1.21"
    kotlin("plugin.spring") version "2.1.21"
    id("org.springframework.boot") version "3.5.16"
    id("io.spring.dependency-management") version "1.1.7"
    id("org.jlleitschuh.gradle.ktlint") version "15.0.1"
}

group = "com.baseflow"
version = "0.1.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict")
        allWarningsAsErrors = true
    }
}

// The case-tab bundle lives in ../case-tab; the app serves its build output from `bundles/`.
// `./gradlew check` runs everything: app tests, the bundle's typecheck and its browser tests.
val caseTab = rootProject.layout.projectDirectory.dir("case-tab")

val caseTabInstall by tasks.registering(Exec::class) {
    workingDir = caseTab.asFile
    commandLine("npm", "ci", "--no-audit", "--no-fund")
    inputs.files(caseTab.file("package.json"), caseTab.file("package-lock.json"))
    outputs.dir(caseTab.dir("node_modules"))
}

val buildCaseTab by tasks.registering(Exec::class) {
    dependsOn(caseTabInstall)
    workingDir = caseTab.asFile
    commandLine("npm", "run", "build")
    inputs.dir(caseTab.dir("src"))
    inputs.files(caseTab.file("build.mjs"), caseTab.file("package-lock.json"))
    outputs.dir(caseTab.dir("dist"))
}

val caseTabTypecheck by tasks.registering(Exec::class) {
    dependsOn(caseTabInstall)
    workingDir = caseTab.asFile
    commandLine("npm", "run", "typecheck")
}

// Seam 2. Needs Chromium once: `npx playwright install chromium` in case-tab/.
val caseTabTest by tasks.registering(Exec::class) {
    dependsOn(buildCaseTab)
    workingDir = caseTab.asFile
    commandLine("npx", "playwright", "test")
}

tasks.processResources {
    from(buildCaseTab) {
        into("bundles")
    }
}

tasks.check {
    dependsOn(caseTabTypecheck, caseTabTest)
}

// Seam 1. Needs Docker for the Testcontainers PostgreSQL.
tasks.withType<Test> {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStackTraces = false
        showCauses = false
    }
}
