import com.github.spotbugs.snom.Confidence
import com.github.spotbugs.snom.Effort
import org.springframework.boot.gradle.tasks.run.BootRun

plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.dependency.management)
    alias(libs.plugins.spotless)
    alias(libs.plugins.spotbugs)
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

// バグの検出（docs/12_ci.md）。レポートは build/reports/spotbugs/main.html
spotbugs {
    toolVersion = libs.versions.spotbugs.asProvider().get()
    effort = Effort.MAX
    reportLevel = Confidence.MEDIUM
    excludeFilter = layout.projectDirectory.file("config/spotbugs/exclude.xml")
}

tasks.spotbugsMain {
    reports.create("html") { required = true }
    reports.create("xml") { required = true }
}

// テストコードは対象にしない（テスト特有の書き方への指摘が多く、本番の不具合にはつながらないため）
tasks.spotbugsTest {
    enabled = false
}

// パフォーマンステスト用の起動（docs/10_performance_test.md）。計測用 DB につなぎ、AWS にはつながない
tasks.register<BootRun>("bootRunPerf") {
    description = "パフォーマンステスト用の設定（perf/application-perf.yml）でアプリを起動する"
    group = "application"
    mainClass = "com.example.raisetimeline.RaiseTimelineApplication"
    classpath = sourceSets.main.get().runtimeClasspath
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
    // bootRun の既定は起動の速さを優先して JIT の最適化を抑える。本番と同じ最適化で測るため無効にする
    optimizedLaunch = false
    // 本番の Fargate（メモリ 2GB・ヒープはその半分）に合わせてヒープを固定する
    jvmArgs("-Xms1g", "-Xmx1g")
    args(
        "--spring.profiles.active=perf",
        "--spring.config.additional-location=file:../perf/",
    )
}

// E2E テスト用の起動（docs/11_e2e_test.md）。E2E 用の DB と S3 互換ストレージにつなぎ、AWS にはつながない
tasks.register<BootRun>("bootRunE2e") {
    description = "E2E テスト用の設定（e2e/application-e2e.yml）でアプリを起動する"
    group = "application"
    mainClass = "com.example.raisetimeline.RaiseTimelineApplication"
    classpath = sourceSets.main.get().runtimeClasspath
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
    args(
        "--spring.profiles.active=e2e",
        "--spring.config.additional-location=file:../e2e/",
    )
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
