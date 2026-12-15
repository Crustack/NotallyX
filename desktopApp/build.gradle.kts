import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktfmt)
    alias(libs.plugins.koin.compiler)
    id("notallyx.kotlin.convention")
}

kotlin {
    jvm("desktop") { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

    sourceSets {
        named("desktopMain") {
            dependencies {
                implementation(project(":shared"))
                implementation(project(":composeApp"))
                implementation(compose.desktop.currentOs)
                implementation(compose.materialIconsExtended)
                implementation(libs.compose.material3.desktop)
                implementation(libs.koin.core)
            }
        }
        named("desktopTest") {
            dependencies {
                implementation(project(":test-common"))
                implementation(libs.junit)
                implementation(libs.assertj)
                implementation(libs.kotlinx.coroutines.test)
                implementation(
                    "org.jetbrains.compose.ui:ui-test-junit4:${libs.versions.composeMultiplatform.get()}"
                )
                implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
                implementation("org.jetbrains.skiko:skiko-awt-runtime-linux-x64:0.150.2")
                implementation("org.jetbrains.skiko:skiko-awt-runtime-macos-x64:0.150.2")
                implementation("org.jetbrains.skiko:skiko-awt-runtime-macos-arm64:0.150.2")
                implementation("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:0.150.2")
                implementation(libs.compose.desktop.currentOs)
                implementation(libs.compose.material3.desktop)
                implementation(libs.koin.test)
            }
        }
    }
}

val isBetaBuild =
    providers
        .gradleProperty("notallyx.beta")
        .map { it.equals("true", ignoreCase = true) }
        .getOrElse(false)
val rawAppVersionName = project.findProperty("app.versionName")?.toString()?.trim().orEmpty()
val rawAppVersionCode = project.findProperty("app.versionCode")?.toString()?.trim().orEmpty()
val desktopPackageVersion =
    Regex("""^(\d+\.\d+\.\d+)""").find(rawAppVersionName)?.groupValues?.get(1) ?: "1.0.0"
val desktopDisplayAppName = if (isBetaBuild) "NotallyX BETA" else "NotallyX"
val desktopAppDataDirName = if (isBetaBuild) "NotallyX-BETA" else "NotallyX"
val desktopVersionName =
    rawAppVersionName
        .ifEmpty { desktopPackageVersion }
        .let { base ->
            if (isBetaBuild && !base.endsWith("-BETA", ignoreCase = true)) "$base-BETA" else base
        }

val generateDesktopVersionProperties =
    tasks.register("generateDesktopVersionProperties") {
        val outputDir = layout.buildDirectory.dir("generated/desktopResources")
        val versionNameProp = desktopVersionName
        val versionCodeProp = rawAppVersionCode.ifEmpty { "1" }
        val appNameProp = desktopDisplayAppName
        val appDataDirNameProp = desktopAppDataDirName
        val isBetaProp = isBetaBuild.toString()
        inputs.property("versionName", versionNameProp)
        inputs.property("versionCode", versionCodeProp)
        inputs.property("appName", appNameProp)
        inputs.property("appDataDirName", appDataDirNameProp)
        inputs.property("isBeta", isBetaProp)
        outputs.dir(outputDir)
        doLast {
            val outFile = outputDir.get().file("notallyx_version.properties").asFile
            outFile.parentFile.mkdirs()
            outFile.writeText(
                buildString {
                    appendLine("versionName=$versionNameProp")
                    appendLine("versionCode=$versionCodeProp")
                    appendLine("appName=$appNameProp")
                    appendLine("appDataDirName=$appDataDirNameProp")
                    appendLine("isBeta=$isBetaProp")
                },
                Charsets.UTF_8,
            )
        }
    }

tasks.named<Copy>("desktopProcessResources") { from(generateDesktopVersionProperties) }

compose.desktop {
    application {
        mainClass = "com.philkes.notallyx.desktop.MainKt"
        jvmArgs += listOf("-Xmx512m")
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Rpm)
            modules(
                "java.instrument",
                "java.naming",
                "java.net.http",
                "java.prefs",
                "java.security.jgss",
                "java.security.sasl",
                "java.sql",
                "java.xml",
                "jdk.crypto.ec",
                "jdk.unsupported",
            )
            packageName = if (isBetaBuild) "NotallyX-BETA" else "NotallyX"
            packageVersion = desktopPackageVersion
            description = "Minimalistic, offline-first note-taking app"
            copyright = "© NotallyX contributors"
            vendor = "NotallyX"
            licenseFile.set(rootProject.file("LICENSE.md"))

            windows {
                iconFile.set(project.file("packaging/icons/icon.ico"))
                menuGroup = if (isBetaBuild) "NotallyX BETA" else "NotallyX"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid =
                    if (isBetaBuild) {
                        "b2a4f9c1-7d83-4e65-9c12-6f8a0e3b5d21"
                    } else {
                        "8f4b7e2c-5c3a-4b91-9e1d-3a6c2f8d4e10"
                    }
            }

            linux {
                iconFile.set(project.file("packaging/icons/icon.png"))
                packageName = if (isBetaBuild) "notallyx-beta" else "notallyx"
                debMaintainer = "crustack@users.noreply.github.com"
                menuGroup = "Office"
                appCategory = "Office"
                rpmLicenseType = "GPLv3"
                shortcut = true
            }

            macOS {
                iconFile.set(project.file("packaging/icons/icon.icns"))
                bundleID = if (isBetaBuild) "com.philkes.notallyx.beta" else "com.philkes.notallyx"
                dockName = if (isBetaBuild) "NotallyX BETA" else "NotallyX"
                appCategory = "public.app-category.productivity"
            }
        }
    }
}

tasks.register("verifyDesktopBuild") {
    group = "verification"
    description = "Verifies desktop application compilation, tests, and assembly output."
    dependsOn(tasks.named("desktopTest"), tasks.named("desktopJar"), tasks.named("assemble"))
}

tasks.register<Test>("smbDockerE2ETest") {
    group = "verification"
    description = "Runs the real Docker Samba (SMBv2/SMBv3) end-to-end synchronization test suite."
    dependsOn(tasks.named("desktopMainClasses"), tasks.named("desktopTestClasses"))
    val desktopTestTask = tasks.named<Test>("desktopTest")
    testClassesDirs = desktopTestTask.get().testClassesDirs
    classpath = desktopTestTask.get().classpath
    filter { includeTestsMatching("com.philkes.notallyx.desktop.test.SmbDockerE2ETest") }
    outputs.upToDateWhen { false }
}

tasks.register<Test>("desktopLoadTest") {
    group = "verification"
    description =
        "Runs the 1,000-note Desktop load & latency benchmark and writes MD/JSON reports to desktopApp/build/reports/load-test."
    dependsOn(tasks.named("desktopMainClasses"), tasks.named("desktopTestClasses"))
    val desktopTestTask = tasks.named<Test>("desktopTest")
    testClassesDirs = desktopTestTask.get().testClassesDirs
    classpath = desktopTestTask.get().classpath
    filter {
        includeTestsMatching("com.philkes.notallyx.desktop.performance.DesktopAppLoadBenchmarkTest")
    }
    systemProperty("notallyx.loadTest.full", "true")
    project.findProperty("loadTestNotesCount")?.toString()?.let {
        systemProperty("notallyx.loadTest.notesCount", it)
    }
    project.findProperty("loadTestIterations")?.toString()?.let {
        systemProperty("notallyx.loadTest.iterations", it)
    }
    project.findProperty("loadTestBaseline")?.toString()?.let {
        systemProperty("notallyx.loadTest.baseline", it)
    }
    project.findProperty("loadTestEnforceBudgets")?.toString()?.let {
        systemProperty("notallyx.loadTest.enforceBudgets", it)
    }
    systemProperty(
        "notallyx.loadTest.outputDir",
        layout.buildDirectory.dir("reports/load-test").get().asFile.absolutePath,
    )
    testLogging { showStandardStreams = true }
    outputs.upToDateWhen { false }
}

tasks.register<Test>("copyDesktopScreenshotsToDocumentation") {
    group = "documentation"
    description =
        "Generates promotional Desktop screenshots into VitePress documentation generated/screenshots/desktop."
    val desktopTestTask = tasks.named<Test>("desktopTest")
    testClassesDirs = desktopTestTask.get().testClassesDirs
    classpath = desktopTestTask.get().classpath
    filter {
        includeTestsMatching(
            "com.philkes.notallyx.desktop.screenshot.DesktopDocsScreenshotGeneratorTest"
        )
    }
    systemProperty(
        "notallyx.desktop.screenshots.outputDir",
        rootProject.file("documentation/public/generated/screenshots/desktop").absolutePath,
    )
    systemProperty(
        "notallyx.android.hero.screenshots.outputDir",
        rootProject.file("documentation/public/generated/screenshots/android").absolutePath,
    )
    outputs.upToDateWhen { false }
}

configurations
    .matching { it.name.contains("Desktop") || it.name.contains("desktop") }
    .configureEach {
        resolutionStrategy.dependencySubstitution {
            substitute(module("androidx.compose.ui:ui-test"))
                .using(
                    module(
                        "org.jetbrains.compose.ui:ui-test:${libs.versions.composeMultiplatform.get()}"
                    )
                )
            substitute(module("androidx.compose.ui:ui-test-junit4"))
                .using(
                    module(
                        "org.jetbrains.compose.ui:ui-test-junit4:${libs.versions.composeMultiplatform.get()}"
                    )
                )
            substitute(module("androidx.compose.material3:material3"))
                .using(
                    module(
                        "org.jetbrains.compose.material3:material3-desktop:${libs.versions.composeMaterial3.get()}"
                    )
                )
        }
    }

configurations
    .matching { it.name.contains("Desktop") || it.name.contains("desktop") }
    .configureEach {
        exclude(group = "androidx.compose.ui")
        exclude(group = "androidx.compose.foundation")
        exclude(group = "androidx.compose.material")
        exclude(group = "androidx.compose.material3")
        exclude(group = "androidx.compose.material3.adaptive")
        exclude(group = "androidx.compose.animation")
        exclude(group = "androidx.compose", module = "compose-bom")
    }

ktfmt { kotlinLangStyle() }

tasks.withType<Test>().configureEach {
    testLogging {
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showCauses = true
        showExceptions = true
        showStackTraces = true
    }
}
