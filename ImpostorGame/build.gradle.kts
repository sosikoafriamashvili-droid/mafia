plugins {
    java
}

group = "com.impostor"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.maxhenkel.de/repository/public")
}

val withVoice = project.hasProperty("withVoice")

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.2.build.+")
    if (withVoice) {
        // Optional: dead-player voice group (needs the Simple Voice Chat API).
        // If Gradle cannot find this version, check https://maven.maxhenkel.de for the newest one.
        compileOnly("de.maxhenkel.voicechat:voicechat-api:2.6.0")
    }
}

java {
    // Must match the Java version your server runs (Paper 26.x normally runs on Java 25).
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

sourceSets {
    main {
        java {
            if (!withVoice) {
                exclude("**/voice/**")
            }
        }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

tasks.jar {
    archiveBaseName.set("ImpostorGame")
}
