package com.syedm.elpl.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.*
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "Copies compiled ELPL class files into variant artifact output")
abstract class InjectElplClassesTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val inputClasses: DirectoryProperty

    @get:OutputDirectory
    abstract val outputClasses: DirectoryProperty

    @TaskAction
    fun execute() {
        val input = inputClasses.get().asFile
        val output = outputClasses.get().asFile
        output.deleteRecursively()
        if (input.exists()) {
            input.copyRecursively(output, overwrite = true)
        }
    }
}
