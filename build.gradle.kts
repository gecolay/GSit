import io.papermc.paperweight.userdev.PaperweightUserDependenciesExtension
import io.papermc.paperweight.userdev.PaperweightUserExtension
import io.papermc.paperweight.userdev.ReobfArtifactConfiguration
import io.papermc.paperweight.util.constants.REOBF_CONFIG
import io.papermc.paperweight.util.constants.SPIGOT_NAMESPACE

plugins {
    `java-library`
    `maven-publish`
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24" apply false
}

class McVersionModule(val project: Project) {
    val name: String = project.name
    val version: List<Int> = name.removePrefix("v").split('_').map(String::toInt)
    val devBundle = project.property("mcv.devBundle").toString()
    val java = project.property("mcv.java").toString().toInt()
    val release = project.property("mcv.release").toString().toInt()
    val craftBukkitPackage = project.findProperty("mcv.craftBukkitPackage")?.toString() ?: "org.bukkit.craftbukkit"
    val obfuscated = project.findProperty("mcv.obfuscated")?.toString()?.toBoolean() ?: true
    val removedSources = project.findProperty("mcv.removedSources")?.toString()?.split(',')?.map(String::trim)?.filter(String::isNotEmpty) ?: emptyList()
}

val versionOrder = Comparator<List<Int>> { a, b -> a.zip(b).map { (x, y) -> x.compareTo(y) }.firstOrNull { it != 0 } ?: a.size.compareTo(b.size) }

val mcVersionModules = subprojects
    .filter { it.projectDir.parentFile == rootDir.resolve("mcv") && it.projectDir.resolve("gradle.properties").isFile }
    .map(::McVersionModule)
    .sortedWith(compareBy(versionOrder) { it.version })

val apiOnly = providers.gradleProperty("apiOnly").map(String::toBoolean).getOrElse(false)

allprojects {
    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://maven.enginehub.org/repo/") {
            content {
                includeGroupByRegex("com\\.sk89q(\\..*)?")
                includeGroupByRegex("org\\.enginehub(\\..*)?")
            }
        }
        maven("https://repo.extendedclip.com/content/repositories/placeholderapi/") {
            content { includeGroup("me.clip") }
        }
        maven("https://jitpack.io/") {
            content { includeGroupByRegex("com\\.github\\..*") }
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
    }

    tasks.withType<Javadoc>().configureEach {
        options.encoding = "UTF-8"
    }
}

findProject(":legacy")?.run {
    apply(plugin = "java-library")

    dependencies {
        "compileOnly"(project(":core"))
        "compileOnly"("io.papermc.paper:paper-api:1.20.4-R0.1-SNAPSHOT")
    }

    configure<JavaPluginExtension> {
        disableAutoTargetJvm()
        toolchain.languageVersion = JavaLanguageVersion.of(25)
    }

    tasks.withType<JavaCompile>().configureEach {
        options.release = 16
    }
}

mcVersionModules.forEachIndexed { index, mcVersionModule ->
    val ancestors = mcVersionModules.subList(0, index).reversed()
    val ancestorSources = ancestors.mapIndexed { ancestorIndex, ancestor ->
        val removedSources = (listOf(mcVersionModule) + ancestors.subList(0, ancestorIndex)).flatMap { it.removedSources }
        Triple(ancestor.name, ancestor.project.layout.projectDirectory.dir("src/main/java"), removedSources)
    }

    mcVersionModule.project.run {
        apply(plugin = "java-library")
        apply(plugin = "io.papermc.paperweight.userdev")

        dependencies {
            "compileOnly"(project(":core"))
        }
        (dependencies as ExtensionAware).extensions.getByType<PaperweightUserDependenciesExtension>().paperDevBundle(mcVersionModule.devBundle)

        extensions.configure<PaperweightUserExtension> {
            reobfArtifactConfiguration = if(mcVersionModule.obfuscated) ReobfArtifactConfiguration.REOBF_PRODUCTION else ReobfArtifactConfiguration.MOJANG_PRODUCTION
        }

        configure<JavaPluginExtension> {
            disableAutoTargetJvm()
            toolchain.languageVersion = JavaLanguageVersion.of(mcVersionModule.java)
        }

        tasks.withType<JavaCompile>().configureEach {
            options.release = mcVersionModule.release
        }

        val ownSources = layout.projectDirectory.dir("src/main/java")
        val inheritSources = tasks.register<Sync>("inheritSources") {
            group = "build"
            description = "Copies the sources this module inherits from older modules, rewritten to this module's packages."

            val target = mcVersionModule.name
            val craftBukkitPackage = mcVersionModule.craftBukkitPackage
            val ownSourceDir = ownSources.asFile
            val mcvPackage = Regex("""dev\.geco\.gsit\.mcv\.v[0-9_]+\.""")
            val versionedCraftBukkitPackage = Regex("""org\.bukkit\.craftbukkit\.v[0-9]+_[0-9]+_R[0-9]+""")

            inputs.files(ownSources).withPropertyName("ownSources")
            inputs.property("craftBukkitPackage", craftBukkitPackage)
            into(layout.buildDirectory.dir("generated/sources/inherited/java/main"))
            duplicatesStrategy = DuplicatesStrategy.EXCLUDE

            ancestorSources.forEach { (ancestor, ancestorSourceDir, removedSources) ->
                from(ancestorSourceDir) {
                    exclude(removedSources.map { "dev/geco/gsit/mcv/$ancestor/$it" })
                    eachFile {
                        path = path.replace("/mcv/$ancestor/", "/mcv/$target/")
                        if(ownSourceDir.resolve(path).exists()) exclude()
                    }
                    filter { line -> line.replace(mcvPackage, "dev.geco.gsit.mcv.$target.").replace(versionedCraftBukkitPackage, craftBukkitPackage) }
                }
            }
        }

        the<SourceSetContainer>()["main"].java.srcDir(inheritSources)
    }
}

java {
    disableAutoTargetJvm()
}

dependencies {
    implementation(project(":core"))
    if(findProject(":legacy") != null) implementation(project(":legacy"))
    mcVersionModules.forEach { mcVersionModule ->
        implementation(project(mcVersionModule.project.path, if(mcVersionModule.obfuscated) REOBF_CONFIG else "default"))
    }
}

tasks {
    jar {
        enabled = false
    }

    val platforms = mapOf(
        "dev" to "https://github.com/gecolay/GSit",
        "github" to "https://github.com/gecolay/GSit",
        "modrinth" to "https://modrinth.com/plugin/gsit",
        "spigot" to "https://www.spigotmc.org/resources/GSit.62325",
        "paper" to "https://hangar.papermc.io/gecolay/GSit",
        "curseforge" to "https://www.curseforge.com/minecraft/bukkit-plugins/gsit"
    )

    val pluginClasspath = configurations.runtimeClasspath

    val pluginJars = platforms.map { (platform, website) ->
        val taskSuffix = platform.replaceFirstChar { it.uppercase() }

        val pluginYml = register<ProcessResources>("processPluginYml$taskSuffix") {
            val props = mapOf(
                "name" to project.name,
                "version" to project.version.toString(),
                "description" to project.description.orEmpty(),
                "website" to website,
                "source" to platform,
                "main" to "${project.group}.${project.name}Main"
            )
            inputs.properties(props)

            from("resources") {
                include("plugin.yml")
            }
            into(layout.buildDirectory.dir("generated/resources/$platform"))

            expand(props)
        }

        register<Jar>("pluginJar$taskSuffix") {
            group = "build"
            description = "Assembles the plugin jar for $platform."

            destinationDirectory = layout.buildDirectory.dir(if(platform == "dev") "libs" else "libs/$platform")

            dependsOn(pluginClasspath)
            from({ pluginClasspath.get().map { zipTree(it) } }) {
                exclude("META-INF/MANIFEST.MF")
            }
            from("resources") {
                exclude("plugin.yml")
            }
            from(pluginYml)

            manifest {
                attributes["paperweight-mappings-namespace"] = SPIGOT_NAMESPACE
            }
        }
    }

    assemble {
        dependsOn(pluginJars)
    }
}

if(!apiOnly) {
    publishing {
        publications {
            create<MavenPublication>("maven") {
                groupId = project.group.toString()
                artifactId = project.name
                version = project.version.toString()
                artifact(tasks.named("pluginJarDev"))
            }
        }
    }
}
