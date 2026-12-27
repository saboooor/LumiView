plugins {
    java
}

group = "io.github.saboooor"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.codemc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.178-stable")
    compileOnly("com.github.retrooper:packetevents-spigot:2.14.0")
    testImplementation("io.papermc.paper:paper-api:26.3.build.178-stable")
    testImplementation("com.github.retrooper:packetevents-spigot:2.14.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testImplementation("org.mockito:mockito-core:5.23.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

fun registerLint(sources: SourceSet, compilePath: FileCollection) =
    tasks.register<JavaCompile>(sources.getTaskName("lint", "java")) {
        source(sources.allJava)
        classpath = compilePath
        destinationDirectory.set(layout.buildDirectory.dir("lint/${sources.name}"))
        options.compilerArgs.addAll(listOf("-Xlint:all,-classfile,-processing", "-Werror"))
    }

val lintJava = registerLint(sourceSets.main.get(), configurations.compileClasspath.get())
val lintTestJava = registerLint(
    sourceSets.test.get(),
    files(lintJava.flatMap { it.destinationDirectory }) + configurations.testCompileClasspath.get()
)

tasks.register("lint") {
    group = "verification"
    description = "Checks production and test sources with javac warnings treated as errors."
    dependsOn(lintJava, lintTestJava)
}

tasks.processResources {
    val pluginVersion = project.version.toString()
    inputs.property("version", pluginVersion)
    filesMatching("plugin.yml") {
        expand("version" to pluginVersion)
    }
}
