rootProject.name = "GSit"

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

include(":core")

val apiOnly = providers.gradleProperty("apiOnly").map(String::toBoolean).getOrElse(false)

if(!apiOnly) {
    file("mcv").listFiles { file -> file.resolve("gradle.properties").isFile || file.resolve("src").isDirectory }!!.sortedBy { it.name }.forEach {
        include(":${it.name}")
        project(":${it.name}").projectDir = it
    }
}
