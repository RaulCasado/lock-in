package com.raul.lockin.core.domain

import java.io.File

internal class SourceFile(
    val relativePath: String,
    val file: File,
    val rawLines: List<String>,
) {
    val codeLines: List<String> = rawLines.map { line ->
        val trimmed = line.trimStart()
        if (trimmed.startsWith("//") || trimmed.startsWith("/*") || trimmed.startsWith("*")) "" else line
    }
}

internal object Sources {
    val root: File = File("..").canonicalFile
    private val modules: List<File> by lazy {
        root.listFiles().orEmpty().filter { File(it, "src/main/kotlin").isDirectory }.sortedBy { it.name }
    }
    val mainKotlin: List<SourceFile> by lazy {
        modules.flatMap { kotlinFiles(File(it, "src/main/kotlin")) }.sortedBy { it.relativePath }
    }
    val kotlinForSuppressions: List<SourceFile> by lazy {
        modules.flatMap { module ->
            listOf("src/main/kotlin", "src/test/kotlin", "src/androidTest/kotlin")
                .map { File(module, it) }.filter { it.isDirectory }.flatMap(::kotlinFiles)
        }.sortedBy { it.relativePath }
    }
    fun kotlinUnder(relativeDir: String): List<SourceFile> = kotlinFiles(File(root, relativeDir)).sortedBy { it.relativePath }
    fun relativePath(file: File): String = root.toPath().relativize(file.toPath()).toString().replace(File.separatorChar, '/')
    private fun kotlinFiles(directory: File): List<SourceFile> = directory.walkTopDown()
        .filter { it.isFile && it.extension == "kt" }.map { SourceFile(relativePath(it), it, it.readLines()) }.toList()
}
