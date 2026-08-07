plugins {
    `groovy`
    `java-gradle-plugin`
}

repositories {
    gradlePluginPortal()
}

gradlePlugin {
    plugins {
        create("dungeoneer-rust-compile") {
            id = "dungeoneer.rust-compile"
            implementationClass = "dungeoneer.RustCompilePlugin"
        }
    }
}
