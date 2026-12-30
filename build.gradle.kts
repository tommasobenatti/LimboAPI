import com.github.spotbugs.snom.SpotBugsExtension
import com.github.spotbugs.snom.SpotBugsTask
import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import java.security.MessageDigest
import java.util.HexFormat

plugins {
    java
    checkstyle
    alias(libs.plugins.gradle.shadow) apply false
    alias(libs.plugins.gradle.spotbugs) apply false
    alias(libs.plugins.gradle.licenser) apply false
}

// CI can recover the pinned libraries from our verified release while Elytrium Maven is offline.
// Only dependency classes enter this task. All LimboAPI classes are compiled from the checkout.
providers.gradleProperty("elytriumBundle").orNull?.let { path ->
    val bundle = file(path)
    val expected = "3650a6d1c57dab3f51d5205a274c6c75e01c453eb647ca22cdd6abda0c0995e0"
    val digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bundle.readBytes()))
    require(digest == expected) { "Unexpected MCExp CTD410.1 dependency bundle" }
    val dependencies = tasks.register<ShadowJar>("restoreElytrium") {
        archiveFileName.set("elytrium-dependencies.jar")
        destinationDirectory.set(layout.buildDirectory.dir("dependencies"))
        from(zipTree(bundle)) {
            include("net/elytrium/commons/utils/**/*.class")
            include("net/elytrium/limboapi/thirdparty/commons/**/*.class")
            include("net/elytrium/limboapi/thirdparty/fastprepare/**/*.class")
            exclude("**/PreparedPacketFactory.class")
        }
        relocate("net.elytrium.limboapi.thirdparty.commons", "net.elytrium.commons")
        relocate("net.elytrium.limboapi.thirdparty.fastprepare", "net.elytrium.fastprepare")
        relocate("net.elytrium.limboapi.thirdparty.snakeyaml", "org.yaml.snakeyaml")
    }
    extra["elytriumDependencies"] = files(dependencies)
}

allprojects {
    apply(plugin = "checkstyle")
    apply(plugin = "com.github.spotbugs")
    apply(plugin = "net.minecraftforge.licenser")

    group = "net.elytrium.limboapi"
    version = "1.1.27-MCExp-CTD439.1"

    tasks.withType<JavaCompile> {
        sourceCompatibility = JavaVersion.VERSION_25.toString()
        targetCompatibility = JavaVersion.VERSION_25.toString()
    }

    checkstyle {
        toolVersion = "10.12.1"
        configFile = file("$rootDir/config/checkstyle/checkstyle.xml")
        configProperties = mapOf("configDirectory" to "$rootDir/config/checkstyle")
        maxErrors = 0
        maxWarnings = 0
    }

    extensions.configure<SpotBugsExtension> {
        excludeFilter.set(file("${rootDir}/config/spotbugs/suppressions.xml"))
    }

    tasks.withType<SpotBugsTask>() {
        reports.create("html") {
            required.set(true)
            outputLocation.set(layout.buildDirectory.file("reports/spotbugs/main/spotbugs.html"))
            setStylesheet("fancy-hist.xsl")
        }
    }
}

fun getCurrentShortRevision(): String {
    val suppliedRevision = providers.gradleProperty("gitRevision").orNull
    if (suppliedRevision != null) {
        require(suppliedRevision.matches(Regex("[a-f0-9]{7,40}(-dirty)?")))
        return suppliedRevision
    }
    val process = ProcessBuilder("git", "describe", "--always", "--dirty", "--abbrev=7", "--exclude=*")
        .directory(rootDir)
        .start()
    val revision = process.inputStream.bufferedReader().use { it.readText().trim() }
    return if (process.waitFor() == 0 && revision.isNotEmpty()) revision else "unknown"
}

// Make the function available to subprojects via extra properties
extra["getCurrentShortRevision"] = ::getCurrentShortRevision
