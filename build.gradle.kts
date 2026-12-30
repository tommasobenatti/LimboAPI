import com.github.spotbugs.snom.SpotBugsExtension
import com.github.spotbugs.snom.SpotBugsTask

plugins {
    java
    checkstyle
    alias(libs.plugins.gradle.spotbugs) apply false
    alias(libs.plugins.gradle.licenser) apply false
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
