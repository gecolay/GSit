plugins {
    `java-library`
    `maven-publish`
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.4.build.52-alpha")
    compileOnly("com.sk89q.worldguard:worldguard-bukkit:7.0.20") {
        exclude("com.google.guava", "guava")
        exclude("com.google.code.gson", "gson")
        exclude("it.unimi.dsi", "fastutil")
    }
    compileOnly("me.clip:placeholderapi:2.12.3")
    compileOnly("com.github.GriefPrevention:GriefPrevention:18.0.0")
    compileOnly("com.intellectualsites.plotsquared:plotsquared-core:7.6.1")
}

java {
    disableAutoTargetJvm()
    toolchain.languageVersion = JavaLanguageVersion.of(25)
    withSourcesJar()
}

tasks.compileJava {
    options.release = 16
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            groupId = project.group.toString()
            artifactId = project.name
            version = project.version.toString()
            from(project.components["java"])
        }

        if(providers.gradleProperty("apiOnly").map(String::toBoolean).getOrElse(false)) {
            create<MavenPublication>("api") {
                groupId = project.group.toString()
                artifactId = rootProject.name
                version = project.version.toString()
                artifact(tasks.jar)
                artifact(tasks.named("sourcesJar"))
            }
        }
    }
}
