package dev.krach.blocks.project

import java.io.File

/**
 * Projects kept as `.krach` files in a directory.
 *
 * Both platforms use this: the desktop app points it at the user's data directory, the Android app
 * at its private files directory.
 */
class FileProjectStore(private val directory: File) : ProjectStore {

    override val label: String get() = directory.absolutePath

    private fun fileFor(name: String): File = File(directory, "${sanitize(name)}.${ProjectSerialization.EXTENSION}")

    override fun list(): List<String> =
        directory.listFiles()
            ?.filter { it.isFile && it.extension == ProjectSerialization.EXTENSION }
            ?.map { it.nameWithoutExtension }
            ?.sorted()
            .orEmpty()

    override fun save(name: String, contents: String) {
        directory.mkdirs()
        fileFor(name).writeText(contents)
    }

    override fun load(name: String): String? = fileFor(name).takeIf { it.isFile }?.readText()

    override fun delete(name: String) {
        fileFor(name).delete()
    }

    private companion object {
        /** Keeps a project name from escaping the directory or upsetting the filesystem. */
        fun sanitize(name: String): String =
            name.map { if (it.isLetterOrDigit() || it == ' ' || it == '-' || it == '_') it else '_' }
                .joinToString("")
                .trim()
                .ifEmpty { "project" }
                .take(80)
    }
}
