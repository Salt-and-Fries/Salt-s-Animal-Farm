pluginManagement {
    repositories {
        maven {
            name = "Prism"
            url = uri("https://maven.leclowndu93150.dev/releases")
        }
        gradlePluginPortal()
        mavenCentral()
        maven {
            name = "Fabric"
            url = uri("https://maven.fabricmc.net/")
        }
        maven {
            name = "NeoForge"
            url = uri("https://maven.neoforged.net/releases")
        }
        maven {
            name = "Sponge"
            url = uri("https://repo.spongepowered.org/repository/maven-public/")
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("dev.prism.settings") version "0.6.4"
}

rootProject.name = "Salts Animal Farm"

prism {
    version("26.3") {
        common()
        fabric()
        neoforge()
    }
    version("26.2") {
        common()
        fabric()
        neoforge()
    }
    version("26.1.2") {
        common()
        fabric()
        neoforge()
    }
    version("1.21.11") {
        common()
        fabric()
        neoforge()
    }
    version("1.21.1") {
        common()
        fabric()
        neoforge()
    }
    version("1.20.1") {
        common()
        fabric()
        forge()
    }
}
