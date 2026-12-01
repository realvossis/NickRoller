import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.19.4"
    id("ploceus") version "1.19.2"
    id("org.jetbrains.kotlin.jvm") version "2.4.21"
}

val modId = property("mod_id") as String
val modName = property("mod_name") as String
val modVersion = property("mod_version") as String
val javaVersion = (property("java_version") as String).toInt()
val minecraftVersion = property("minecraft_version") as String

group = property("mod_group") as String
version = "$modVersion-${minecraftVersion}_ornithe"
base.archivesName.set(modName)

repositories {
    mavenCentral()
    google()
    maven("https://maven.ornithemc.net/releases")
    maven("https://maven.cloverclient.com/releases")
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.polyfrost.org/releases")
    maven("https://repo.polyfrost.org/snapshots")
    maven("https://repo.hypixel.net/repository/Hypixel/")
}

ploceus {
    setIntermediaryGeneration(2)
}

loom {
    runConfigs.remove(runConfigs["server"])
    if (providers.gradleProperty("selfTest").isPresent) {
        runConfigs["client"].vmArg("-Dnickroller.selftest=true")
        // -PselfTestSize=854x480 checks a small window; the default is 1280x720.
        val size = (providers.gradleProperty("selfTestSize").orNull ?: "1280x720").split("x")
        runConfigs["client"].programArgs("--width", size[0], "--height", size[1])
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(ploceus.mcpMappings("stable", minecraftVersion, "22"))
    modImplementation("net.fabricmc:fabric-loader:${property("fabric_loader_version")}")
    ploceus.dependOsl(property("osl_version") as String)

    implementation(kotlin("stdlib"))
    modImplementation("org.polyfrost.oneconfig:$minecraftVersion-ornithe:${property("oneconfig_version")}")
    modImplementation("org.polyfrost:mod-api-fabric:${property("hypixel_mod_api_version")}")

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    val props = mapOf("mod_id" to modId, "mod_name" to modName, "mod_version" to modVersion, "java_version" to javaVersion)
    inputs.properties(props)
    filesMatching(listOf("fabric.mod.json", "mixins.$modId.json")) { expand(props) }
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion))
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(javaVersion)
}

kotlin {
    jvmToolchain(javaVersion)
    compilerOptions { jvmTarget.set(JvmTarget.fromTarget(javaVersion.toString())) }
}

tasks.test {
    useJUnitPlatform()
}
