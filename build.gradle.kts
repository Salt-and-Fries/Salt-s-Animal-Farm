plugins {
    id("dev.prism")
}

group = "org.betterLostItems"
version = providers.gradleProperty("mod_version").get()

allprojects {
    repositories {
        maven {
            name = "Terraformers"
            url = uri("https://maven.terraformersmc.com/")
        }
    }
}

// The two older model layouts need different texture names and UVs. Convert
// once per layout at build time so both loaders use the same artwork.
fun legacyArt(layoutName: String) = tasks.register<Exec>("prepare${layoutName}AnimalArt") {
    val script = rootProject.file("scripts/LegacyAnimalArt.java")
    val source = rootProject.file("shared")
    val target = rootProject.layout.buildDirectory.dir("generated/animal-art/$layoutName")
    inputs.file(script)
    inputs.dir(source)
    outputs.dir(target)
    commandLine("${System.getProperty("java.home")}/bin/java", script, layoutName, source, target.get().asFile)
}

val classicArt = legacyArt("Classic")
val climateArt = legacyArt("Climate")
subprojects {
    if (name in listOf("fabric", "forge", "neoforge")) {
        val game = parent!!.name
        pluginManager.withPlugin("java") {
            // Prism resolves a concrete game version. Both loader distributions
            // cover the patch line, including their source archives.
            if (game == "26.4.1") {
                val distribution = extensions.getByType<BasePluginExtension>().archivesName.map {
                    it.replace("-26.4.1-", "-26.4.x-")
                }
                tasks.withType<Jar>().configureEach { archiveBaseName.set(distribution) }
            }
            extensions.getByType<SourceSetContainer>().named("main") {
                when (game) {
                    "1.20.1", "1.21.1" -> resources.srcDir(classicArt)
                    "1.21.11" -> resources.srcDir(climateArt)
                    else -> resources.srcDir(rootProject.file("shared"))
                }
            }
        }
    }
}

prism {
    metadata {
        modId = "salts_animal_farm"
        name = "Salt's Animal Farm"
        description = "Adds farm animal comfort tasks, weather reactions, fear responses, weight-based loot, and debug tools. Original idea by u/Axoladdy. Malnutrition textures by Magex.ya."
        license = "MIT"
    }

    version("26.4.1") {
        minecraftVersions("26.4", "26.4.1")

        common {
            compileOnly("com.google.code.gson:gson:2.10.1")
        }

        fabric {
            loaderVersion = "0.20.1"
            fabricApi("0.170.0+26.4.1")
            datagen()

            dependencies {
                modCompileOnly("com.terraformersmc:modmenu:22.0.0-rc.3")
                if (project.hasProperty("includeModMenu")) {
                    modRuntimeOnly("com.terraformersmc:modmenu:22.0.0-rc.3")
                }
            }
        }

        neoforge {
            loaderVersion = "26.4.1.3-beta"
        }
    }

    version("26.3") {
        common {
            compileOnly("com.google.code.gson:gson:2.10.1")
        }

        fabric {
            loaderVersion = "0.20.1"
            fabricApi("0.165.0+26.3")
            datagen()

            dependencies {
                modCompileOnly("com.terraformersmc:modmenu:21.0.0")
                if (project.hasProperty("includeModMenu")) {
                    modRuntimeOnly("com.terraformersmc:modmenu:21.0.0")
                }
            }
        }

        neoforge {
            loaderVersion = "26.3.0.99"
        }
    }

    version("26.2") {
        common {
            compileOnly("com.google.code.gson:gson:2.10.1")
        }

        fabric {
            loaderVersion = "0.20.1"
            fabricApi("0.161.0+26.2")
            datagen()

            dependencies {
                modCompileOnly("com.terraformersmc:modmenu:20.0.3")
                if (project.hasProperty("includeModMenu")) {
                    modRuntimeOnly("com.terraformersmc:modmenu:20.0.3")
                }
            }
        }

        neoforge {
            loaderVersion = "26.2.0.93"
        }
    }

    version("26.1.2") {
        common {
            compileOnly("com.google.code.gson:gson:2.10.1")
        }

        fabric {
            loaderVersion = "0.19.2"
            fabricApi("0.149.1+26.1.2")
            datagen()

            dependencies {
                modCompileOnly("com.terraformersmc:modmenu:18.0.0-beta.1")
                if (project.hasProperty("includeModMenu")) {
                    modRuntimeOnly("com.terraformersmc:modmenu:18.0.0-beta.1")
                }
            }
        }

        neoforge {
            loaderVersion = "26.1.2.61-beta"
        }
    }

    version("1.21.11") {
        common {
            compileOnly("com.google.code.gson:gson:2.10.1")
        }

        fabric {
            loaderVersion = "0.19.2"
            fabricApi("0.141.4+1.21.11")
            datagen()

            dependencies {
                modCompileOnly("com.terraformersmc:modmenu:17.0.0")
                if (project.hasProperty("includeModMenu")) {
                    modRuntimeOnly("com.terraformersmc:modmenu:17.0.0")
                }
            }
        }

        neoforge {
            loaderVersion = "21.11.42"
        }
    }

    version("1.21.1") {
        common {
            compileOnly("com.google.code.gson:gson:2.10.1")
        }

        fabric {
            loaderVersion = "0.16.10"
            fabricApi("0.116.1+1.21.1")
            datagen()

            dependencies {
                modCompileOnly("com.terraformersmc:modmenu:11.0.3")
                if (project.hasProperty("includeModMenu")) {
                    modRuntimeOnly("com.terraformersmc:modmenu:11.0.3")
                }
            }
        }

        neoforge {
            loaderVersion = "21.1.222"
        }
    }

    version("1.20.1") {
        common {
            compileOnly("com.google.code.gson:gson:2.10.1")
        }

        fabric {
            loaderVersion = "0.16.10"
            fabricApi("0.92.6+1.20.1")
            datagen()

            dependencies {
                modCompileOnly("com.terraformersmc:modmenu:7.2.2")
                if (project.hasProperty("includeModMenu")) {
                    modRuntimeOnly("com.terraformersmc:modmenu:7.2.2")
                }
            }
        }

        forge {
            loaderVersion = "47.4.0"
            loaderVersionRange = "[47,)"
        }
    }
}
