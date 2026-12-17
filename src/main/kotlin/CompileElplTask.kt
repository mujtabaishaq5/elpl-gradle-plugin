package com.syedm.elpl.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.*
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import javax.inject.Inject
import java.io.File
import java.net.URL

@DisableCachingByDefault(because = "Invokes external ELPL compiler process and local dev jar lookup")
abstract class CompileElplTask @Inject constructor(
    private val execOperations: ExecOperations
) : DefaultTask() {

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Internal
    abstract val binExtractionDir: DirectoryProperty

    @get:Internal
    abstract val projectDir: DirectoryProperty

    @get:Input
    abstract val compileSdk: Property<String>

    @get:Input
    abstract val androidSdkDir: Property<String>

    @get:InputFiles
    @get:Classpath
    abstract val dependencyClasspath: ConfigurableFileCollection

    @get:Input
    @get:Optional
    abstract val baseAppPackage: Property<String>

    @TaskAction
    fun execute() {
        val outDir = outputDir.get().asFile
        outDir.deleteRecursively()
        outDir.mkdirs()

        val binDir = binExtractionDir.get().asFile
        binDir.mkdirs()

        // 🔥 Point straight to your local compiler jar at the project root
        val localDevJar = File("/Users/apple/Projects/ELPL-Compiler-NEW-Project/elpl-compiler.jar")
        val compilerJarFile: File

        if (localDevJar.exists()) {
            // Development Mode: Use your freshly compiled local jar instantly!
            compilerJarFile = localDevJar
            println("✅ ELPL: Using LOCAL development compiler jar from -> ${localDevJar.absolutePath}")
        } else {
            println("⚠️ ELPL: Local dev jar not found at ${localDevJar.absolutePath}, falling back to cache...")

            // Production/Global Fallback Mode: Use the global cache & GitHub download
            val userHome = File(System.getProperty("user.home"))
            val globalCacheDir = File(userHome, ".elpl/cache")
            if (!globalCacheDir.exists()) {
                globalCacheDir.mkdirs()
            }

            compilerJarFile = File(globalCacheDir, "elpl-compiler.jar")

            if (!compilerJarFile.exists()) {
                println("=== ELPL: Downloading compiler binary from GitHub Releases ===")
                val downloadUrl = URL("https://github.com/mujtabaishaq5/elpl-gradle-plugin/releases/download/v1.0.17/elpl-compiler.jar")
                downloadUrl.openStream().use { input ->
                    compilerJarFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
        val sdkDir = androidSdkDir.get()
        val sdkVersion = compileSdk.get()

        var androidJarFile = File(sdkDir, "platforms/android-$sdkVersion/android.jar")
        if (!androidJarFile.exists()) {
            val platformsDir = File(sdkDir, "platforms")
            if (platformsDir.exists() && platformsDir.isDirectory) {
                val availableJar = platformsDir.listFiles()
                    ?.filter { it.isDirectory && it.name.startsWith("android-") }
                    ?.map { File(it, "android.jar") }
                    ?.firstOrNull { it.exists() }

                if (availableJar != null) {
                    androidJarFile = availableJar
                }
            }
        }

        if (!androidJarFile.exists()) {
            throw RuntimeException("CRITICAL: android.jar could not be found in '$sdkDir/platforms'. Please install an Android SDK Platform.")
        }

        val androidJar = androidJarFile.absolutePath
        val compilerJar = compilerJarFile.absolutePath

        val kotlinHelpersJarFile = File(projectDir.get().asFile, "libs/kotlin-helpers.jar")
        val kotlinHelpersJar = kotlinHelpersJarFile.absolutePath

        val depPath = dependencyClasspath.files
            .filter { it.name != "kotlin-helpers.jar" }
            .joinToString(File.pathSeparator) { it.absolutePath }

        val fullClasspath = listOf(androidJar, kotlinHelpersJar, depPath)
            .filter { it.isNotEmpty() }
            .joinToString(File.pathSeparator)

        val jvmClassPath = "$compilerJar${File.pathSeparator}$fullClasspath"

        // Replace your current execOperations.exec { ... } block with this:
        execOperations.exec {
            workingDir = projectDir.get().asFile

            val args = mutableListOf(
                "java", "-cp", jvmClassPath, "syed.Main",
                "build",
                "--classpath", fullClasspath,
                "-o", outDir.absolutePath
            )

            // 🔥 Inject the dynamic package name if it was successfully found
            if (baseAppPackage.isPresent && baseAppPackage.get().isNotBlank()) {
                args.add("--base-package")
                args.add(baseAppPackage.get())
            }

            // Add the source directory last
            args.add(sourceDir.get().asFile.absolutePath)

            commandLine(args)

            standardOutput = System.out
            errorOutput = System.err
        }
    }
}

