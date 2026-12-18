import org.jetbrains.changelog.Changelog

plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.4.10"
    id("org.jetbrains.intellij.platform") version "2.18.1"
    id("org.jetbrains.changelog") version "2.2.1"
}

group = "ke.co.coterie.plugins"
version = providers.gradleProperty("pluginVersion").get()

changelog {
    version = providers.gradleProperty("pluginVersion")
    groups.empty()
}

val renderedChangeNotes: String = changelog.run {
    renderItem(
        (getOrNull(version.get()) ?: getLatest())
            .withHeader(false)
            .withEmptySections(false),
        Changelog.OutputType.HTML,
    )
}

repositories {
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

// Read more: https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin.html
dependencies {
    testImplementation("junit:junit:4.13.2")

    intellijPlatform {
        intellijIdea("2026.2")
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)

        // Add plugin dependencies for compilation here:
        // implementation("com.google.code.gson:gson:2.10.1")

        // Bundled JSON support — needed for JSON PSI (com.intellij.json.psi) used to map
        // caret/selection in the glTF JSON to the corresponding materials.
        bundledPlugin("com.intellij.modules.json")

        // JCEF moved out of the platform core into its own bundled plugin in 2026.2;
        // it provides JBCefBrowser and the org.cef.* resource-handler API.
        bundledPlugin("com.intellij.modules.jcef")
    }
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "262"
            // Targets the 2026.2+ JCEF API with no upper build cap so future
            // 2026.3+ IDE releases remain compatible without manual bumps (#33).
            untilBuild = provider { null }
        }

        changeNotes = renderedChangeNotes
    }

    // JetBrains Marketplace publishing configuration
    // Uncomment and configure when ready to publish
    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN")
    }

    pluginVerification {
        ides {
            recommended()
        }
        // Emit a Markdown report (alongside the default HTML) so CI can publish
        // it to the GitHub Actions job summary.
        verificationReportsFormats = listOf(
            org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask.VerificationReportsFormats.MARKDOWN,
            org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask.VerificationReportsFormats.HTML,
        )
        // Fail the build on EVERY verification problem except deprecated-API
        // usages. Anything the verifier flags (internal, scheduled-for-removal,
        // experimental, compatibility, structural, missing-dependency, ...) must
        // break CI so it is caught before release instead of at Marketplace upload.
        //
        // DEPRECATED_API_USAGES is the one intentional exclusion: the 2026.2+
        // out-of-process JCEF ("cef_server") bridge invokes the deprecated
        // CefResourceHandler.processRequest/readResponse methods over Thrift, so
        // Model3DResourceHandler must override them to work at runtime.
        failureLevel = (
            org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask.FailureLevel.ALL -
                org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask.FailureLevel.DEPRECATED_API_USAGES
            ).toList()
    }
}

tasks {
    // Set the JVM compatibility versions
    withType<JavaCompile> {
        sourceCompatibility = "21"
        targetCompatibility = "21"
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        // Emit real JVM default methods so Kotlin does not generate delegating
        // override bridges for Java interface default methods (e.g. ToolWindowFactory);
        // those bridges otherwise trip the plugin verifier's deprecated/experimental checks.
        freeCompilerArgs.add("-jvm-default=no-compatibility")
    }
}
