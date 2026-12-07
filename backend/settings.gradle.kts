plugins {
    // ローカルに JDK 25 が無い場合、toolchain で自動ダウンロードする
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "raisetimeline"
