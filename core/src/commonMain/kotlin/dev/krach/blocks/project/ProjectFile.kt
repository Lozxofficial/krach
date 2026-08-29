package dev.krach.blocks.project

import dev.krach.blocks.model.Workspace
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** On-disk shape of a saved project. [format] lets later versions migrate older files. */
@Serializable
data class ProjectFile(
    val format: Int = CURRENT_FORMAT,
    val workspace: Workspace,
) {
    companion object {
        const val CURRENT_FORMAT = 1
    }
}

object ProjectSerialization {
    /** File extension used for saved projects. */
    const val EXTENSION = "krach"

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun encode(workspace: Workspace): String = json.encodeToString(ProjectFile(workspace = workspace))

    /** @throws IllegalArgumentException when the text is not a project this version understands. */
    fun decode(text: String): Workspace {
        val file = try {
            json.decodeFromString<ProjectFile>(text)
        } catch (error: Exception) {
            throw IllegalArgumentException("This does not look like a Krach Blocks project: ${error.message}")
        }
        require(file.format <= ProjectFile.CURRENT_FORMAT) {
            "This project was saved by a newer version of Krach Blocks (format ${file.format})"
        }
        return file.workspace
    }
}

/** Somewhere projects can be kept. Implemented on files for desktop and Android. */
interface ProjectStore {
    /** Human-readable description of where projects land, shown in the save dialog. */
    val label: String

    fun list(): List<String>

    fun save(name: String, contents: String)

    fun load(name: String): String?

    fun delete(name: String)
}

/** Used in previews and tests, and as a fallback when a platform has nowhere to write. */
class InMemoryProjectStore(override val label: String = "memory") : ProjectStore {
    private val entries = linkedMapOf<String, String>()

    override fun list(): List<String> = entries.keys.sorted()

    override fun save(name: String, contents: String) {
        entries[name] = contents
    }

    override fun load(name: String): String? = entries[name]

    override fun delete(name: String) {
        entries.remove(name)
    }
}
