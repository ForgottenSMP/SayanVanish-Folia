pluginManagement {
    repositories {
        mavenLocal()
        gradlePluginPortal()

        maven("https://repo.sayandev.org/snapshots")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.9.0"
    id("org.sayandev.stickynote.settings") version "1.10.6.10"
}

// ---------------------------------------------------------------------------------------------
// org.sayandev.stickynote.settings 1.10.6.10 creates the `stickyNoteLibs` version catalog from
// `org.sayandev:stickynote-catalog:1.10.6.10`. That catalog is not just the compile classpath:
// org.sayandev.plugin.output.ClassGenerator reads the same catalog's `implementation-*` bundles to
// emit org/sayandev/stickynote/generated/StickyNotes.java, i.e. the runtime dependency manifest
// Libby downloads on plugin enable. Overriding a version here therefore fixes both at once, which
// is the only lever available - the coordinates are baked into the published catalog's bundles.
//
// cloud-platform (org.incendo:cloud-paper + org.incendo:cloud-minecraft-extras) shipped as
// 2.0.0-beta.14. Every cloud-minecraft-extras from 2.0.0-beta.13 through 2.0.0-beta.16 compiles
// RichDescription.textDescription() and RichVariable.value() against
// net.kyori.adventure.text.serializer.plain.PlainComponentSerializer, which Adventure 5 deleted;
// paper-api 26.2 bundles Adventure 5.2.0, where only PlainTextComponentSerializer survives. That is
// the exact class that hard-crashed CarbonChat inside MinecraftServer.initPostWorld. 2.0.0 is the
// stable release and uses PlainTextComponentSerializer.
//
// cloud (org.incendo:cloud-core/-kotlin-extensions/-kotlin-coroutines) moves 2.0.0 -> 2.1.0 to stay
// consistent: cloud-bukkit/-brigadier/-minecraft-extras 2.0.0 all require cloud-core 2.1.0, so
// leaving `cloud` at 2.0.0 would put two different cloud-core jars on the plugin classloader (the
// explicit manifest entry and Libby's transitive resolution of cloud-minecraft-extras), whose
// resolution order is not deterministic.
dependencyResolutionManagement {
    versionCatalogs {
        named("stickyNoteLibs") {
            version("cloud-platform", "2.0.0")
            version("cloud", "2.1.0")
        }
    }
}

rootProject.name = "SayanVanish"

include("sayanvanish-api")
include("sayanvanish-bukkit")
include("sayanvanish-proxy")
include("sayanvanish-proxy:sayanvanish-proxy-velocity")
include("sayanvanish-proxy:sayanvanish-proxy-bungeecord")