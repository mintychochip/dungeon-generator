plugins {
    `java-library`
    id("com.gradleup.shadow") version "9.6.1"
    id("xyz.jpenilla.run-paper") version "3.0.2"
    id("dungeoneer.rust-compile")
}

repositories {
    maven("https://repo.papermc.io/repository/maven-public/")
    maven {
        name = "GitHubPackages"
        url = uri("https://maven.pkg.github.com/aincraft-org/extras")
        credentials {
            username = providers.gradleProperty("gpr.user")
                .orElse(providers.environmentVariable("GITHUB_ACTOR"))
                .orNull
            password = providers.gradleProperty("gpr.key")
                .orElse(providers.environmentVariable("GITHUB_TOKEN"))
                .orNull
        }
    }
}

dependencies {
    implementation(project(":dungeon-core"))
    testImplementation(project(":dungeon-core"))
    compileOnly("dev.mintychochip:extras-api:26.8.12.2")
    testImplementation("dev.mintychochip:extras-api:26.8.12.2")
    compileOnly("io.papermc.paper:paper-api:26.2.build.111-stable")

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("io.papermc.paper:paper-api:26.2.build.111-stable")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks {
    processResources {
        from(rootProject.file("vocab.json"))
        filesMatching("plugin.yml") {
            expand(mapOf("version" to project.version))
        }
    }
    shadowJar {
        archiveClassifier.set("")
    }

    runServer {
        minecraftVersion("26.2")
    }
}
