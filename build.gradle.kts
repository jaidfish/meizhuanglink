plugins {
    java
}

group = "dev.jaidfish"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    compileOnly("net.dv8tion:JDA:6.8.0")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}