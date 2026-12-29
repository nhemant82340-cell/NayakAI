package com.nayak.ai.terminal

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Sandboxed workspace file manager for creating, renaming, moving, reading,
 * editing, searching, and zipping/unzipping project files.
 * For external user-selected folders, pair with Android Storage Access Framework (SAF).
 */
class WorkspaceFileManager(private val rootDir: File) {

    init {
        if (!rootDir.exists()) rootDir.mkdirs()
    }

    fun listFiles(dir: File = rootDir): List<File> {
        return dir.listFiles()
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            .orEmpty()
    }

    fun createFolder(parent: File = rootDir, name: String): Result<File> = runCatching {
        val target = safeResolve(parent, name)
        if (!target.mkdirs() && !target.exists()) error("Could not create folder: $name")
        target
    }

    fun createOrWriteFile(parent: File = rootDir, name: String, content: String): Result<File> = runCatching {
        val target = safeResolve(parent, name)
        target.parentFile?.mkdirs()
        target.writeText(content)
        target
    }

    fun readFile(file: File): Result<String> = runCatching {
        require(isInsideRoot(file)) { "Access outside workspace blocked." }
        file.readText()
    }

    fun rename(file: File, newName: String): Result<File> = runCatching {
        require(isInsideRoot(file)) { "Access outside workspace blocked." }
        val target = safeResolve(file.parentFile ?: rootDir, newName)
        if (!file.renameTo(target)) error("Rename failed")
        target
    }

    fun delete(file: File): Result<Boolean> = runCatching {
        require(isInsideRoot(file)) { "Access outside workspace blocked." }
        file.deleteRecursively()
    }

    fun search(query: String): List<File> {
        if (query.isBlank()) return emptyList()
        return rootDir.walkTopDown()
            .filter { it.name.contains(query, ignoreCase = true) }
            .take(100)
            .toList()
    }

    fun zipFolder(source: File, outputZip: File): Result<File> = runCatching {
        require(isInsideRoot(source) && isInsideRoot(outputZip)) { "Access outside workspace blocked." }
        ZipOutputStream(FileOutputStream(outputZip)).use { zos ->
            source.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(source).path
                zos.putNextEntry(ZipEntry(rel))
                FileInputStream(file).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        outputZip
    }

    fun unzip(zipFile: File, destDir: File): Result<File> = runCatching {
        require(isInsideRoot(zipFile) && isInsideRoot(destDir)) { "Access outside workspace blocked." }
        destDir.mkdirs()
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            var entry: ZipEntry?
            while (zis.nextEntry.also { entry = it } != null) {
                val outFile = safeResolve(destDir, entry!!.name)
                if (entry!!.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { zis.copyTo(it) }
                }
                zis.closeEntry()
            }
        }
        destDir
    }

    private fun safeResolve(parent: File, relativePath: String): File {
        val resolved = File(parent, relativePath).canonicalFile
        require(isInsideRoot(resolved)) { "Path traversal blocked." }
        return resolved
    }

    private fun isInsideRoot(file: File): Boolean {
        val rootPath = rootDir.canonicalPath
        val targetPath = file.canonicalPath
        return targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)
    }
}
