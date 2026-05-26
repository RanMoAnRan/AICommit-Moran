plugins {
    id("java")
    id("org.jetbrains.intellij") version "1.17.4"
}

group = "com.moran"
version = "0.8.10"

base {
    archivesName.set("AICommit-Moran")
}

repositories {
    mavenCentral()
}

intellij {
    localPath.set("$projectDir/.idea-sdk/idea-contents")
    plugins.set(listOf("Git4Idea"))
}

tasks {
    patchPluginXml {
        sinceBuild.set("243")
        untilBuild.set("253.*")
    }

    withType<JavaCompile> {
        sourceCompatibility = "17"
        targetCompatibility = "17"
    }

    buildSearchableOptions {
        enabled = false
    }
}
