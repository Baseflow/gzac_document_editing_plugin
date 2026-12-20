plugins {
    kotlin("jvm") version "2.1.21"
    kotlin("plugin.spring") version "2.1.21"
    id("org.springframework.boot") version "3.5.16"
    id("io.spring.dependency-management") version "1.1.7"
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
    }
}

// The case-tab bundle is built in ../case-tab (run `npm ci` there once); the app serves it from `bundles/`.
val caseTab = rootProject.layout.projectDirectory.dir("case-tab")
val buildCaseTab by tasks.registering(Exec::class) {
    workingDir = caseTab.asFile
    commandLine("npm", "run", "build")
    inputs.dir(caseTab.dir("src"))
    inputs.files(caseTab.file("build.mjs"), caseTab.file("package-lock.json"))
    outputs.dir(caseTab.dir("dist"))
}

tasks.processResources {
    from(buildCaseTab) {
        into("bundles")
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}
