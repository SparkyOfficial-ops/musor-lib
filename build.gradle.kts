plugins {
    kotlin("jvm") version "2.4.21"
}

group = "musorlib"
version = "0.1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.277-stable")

    testImplementation(kotlin("test"))
    testImplementation("io.papermc.paper:paper-api:26.3.build.277-stable")
}

kotlin {
    jvmToolchain(25)
}

tasks.test {
    useJUnitPlatform()
}
