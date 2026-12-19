plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.dependency.management)
    alias(libs.plugins.spotless)
    jacoco
}

group = "com.example"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation(libs.springdoc.webmvc.ui)
    // 画像の保存（S3 / S3 互換ストレージ）と、画像の形式・サイズ・EXIF の確認（F04・F09、NFR-05）
    implementation(platform(libs.aws.sdk.bom))
    implementation("software.amazon.awssdk:s3")
    implementation(libs.metadata.extractor)
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
    useJUnitPlatform()
}

// テストのカバレッジ（docs/08_dev_plan.md 2章）。./gradlew test のあと build/reports/jacoco/test/html/index.html を開く
jacoco {
    toolVersion = libs.versions.jacoco.get()
}

tasks.jacocoTestReport {
    reports {
        xml.required = true
        html.required = true
    }
    // ロジックを持たないクラス（起動クラス・DTO・設定値）は数えない
    classDirectories.setFrom(
        files(classDirectories.files.map {
            fileTree(it) {
                exclude(
                    "**/RaiseTimelineApplication*",
                    "**/dto/**",
                    "**/*Properties*",
                )
            }
        }),
    )
}

spotless {
    java {
        googleJavaFormat()
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
}

// API 仕様書（docs/05_api.md 4章）。OpenApiDocumentTest が実装から生成し、コミット済みのものと比べる
val openApiFile = layout.projectDirectory.file("../docs/api/openapi.yaml").asFile

tasks.test {
    finalizedBy(tasks.jacocoTestReport)
    // 仕様書を手で書き換えたときも、テストをやり直してずれを検知する
    inputs.file(openApiFile).optional().withPropertyName("openApiFile")
    systemProperty("openapi.file", openApiFile.absolutePath)
}

tasks.register<Test>("updateOpenApi") {
    description = "実装から API 仕様書（docs/api/openapi.yaml）を生成して書き換える"
    group = "documentation"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    filter { includeTestsMatching("*.OpenApiDocumentTest") }
    systemProperty("openapi.file", openApiFile.absolutePath)
    systemProperty("openapi.update", "true")
    outputs.upToDateWhen { false }
}
