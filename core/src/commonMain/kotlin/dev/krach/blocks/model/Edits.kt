package dev.krach.blocks.model

/**
 * Pure, immutable edits on a [Workspace].
 *
 * Every drag, snap, retype and delete in the editor funnels through one of these, which is why the
 * whole editing model can be tested without touching Compose.
 */
object Edits {

    /** Replaces the block with [id] wherever it lives in the tree. */
    fun transformBlock(workspace: Workspace, id: String, transform: (Block) -> Block): Workspace =
        workspace.copy(
            scripts = workspace.scripts.map { it.copy(blocks = transformList(it.blocks, id, transform)) },
        )

    fun setField(workspace: Workspace, blockId: String, field: String, value: String): Workspace =
        transformBlock(workspace, blockId) { it.withField(field, value) }

    fun setSlot(workspace: Workspace, blockId: String, slot: String, child: Block?): Workspace =
        transformBlock(workspace, blockId) { it.withInput(slot, child) }

    /**
     * Pulls a block out of the workspace so it can be dragged.
     *
     * Statement blocks take everything below them in the same sequence, the way Scratch does;
     * expression blocks come out on their own.
     */
    fun extract(workspace: Workspace, blockId: String): Pair<Workspace, List<Block>> {
        val block = workspace.findBlock(blockId) ?: return workspace to emptyList()
        val takeFollowing = Catalog.specOrNull(block.type)?.shape?.isStatement ?: true
        return remove(workspace, blockId, takeFollowing)
    }

    /** Removes one block, keeping whatever was stacked below it. */
    fun deleteBlock(workspace: Workspace, blockId: String): Workspace {
        val block = workspace.findBlock(blockId) ?: return workspace
        val shape = Catalog.specOrNull(block.type)?.shape
        if (shape != null && shape.isExpression) {
            return remove(workspace, blockId, takeFollowing = false).first
        }
        val position = findSequenceOf(workspace, blockId)
            ?: return remove(workspace, blockId, takeFollowing = false).first
        return updateSequence(workspace, position) { list ->
            list.take(position.index) + list.drop(position.index + 1)
        }
    }

    /** Removes a block and everything stacked below it. */
    fun deleteStack(workspace: Workspace, blockId: String): Workspace =
        remove(workspace, blockId, takeFollowing = true).first

    fun remove(workspace: Workspace, blockId: String, takeFollowing: Boolean): Pair<Workspace, List<Block>> {
        var removed: List<Block> = emptyList()
        val scripts = workspace.scripts.map { script ->
            if (removed.isNotEmpty()) return@map script
            val result = removeFromList(script.blocks, blockId, takeFollowing) ?: return@map script
            removed = result.second
            script.copy(blocks = result.first)
        }
        if (removed.isEmpty()) return workspace to emptyList()
        return normalize(workspace.copy(scripts = scripts)) to removed
    }

    /** Inserts [blocks] into a top-level script at [index]. */
    fun insertIntoScript(workspace: Workspace, scriptId: String, index: Int, blocks: List<Block>): Workspace =
        workspace.copy(
            scripts = workspace.scripts.map { script ->
                if (script.id != scriptId) script else script.copy(blocks = insertAt(script.blocks, index, blocks))
            },
        )

    /** Inserts [blocks] into the mouth [bodyName] of [ownerBlockId] at [index]. */
    fun insertIntoBody(
        workspace: Workspace,
        ownerBlockId: String,
        bodyName: String,
        index: Int,
        blocks: List<Block>,
    ): Workspace = transformBlock(workspace, ownerBlockId) { owner ->
        owner.withBody(bodyName, insertAt(owner.body(bodyName), index, blocks))
    }

    fun addScript(workspace: Workspace, x: Double, y: Double, blocks: List<Block>): Workspace {
        if (blocks.isEmpty()) return workspace
        return workspace.copy(
            scripts = workspace.scripts + Script(newBlockId("s"), x, y, blocks),
        )
    }

    fun moveScript(workspace: Workspace, scriptId: String, x: Double, y: Double): Workspace =
        workspace.copy(
            scripts = workspace.scripts.map { if (it.id == scriptId) it.copy(x = x, y = y) else it },
        )

    /** Brings a script to the front of the paint order, so a dropped stack lands on top. */
    fun raiseScript(workspace: Workspace, scriptId: String): Workspace {
        val script = workspace.script(scriptId) ?: return workspace
        return workspace.copy(scripts = workspace.scripts.filterNot { it.id == scriptId } + script)
    }

    fun addVariable(workspace: Workspace, name: String): Workspace {
        val clean = name.trim()
        if (clean.isEmpty() || clean in workspace.variables) return workspace
        return workspace.copy(variables = workspace.variables + clean)
    }

    fun addList(workspace: Workspace, name: String): Workspace {
        val clean = name.trim()
        if (clean.isEmpty() || clean in workspace.lists) return workspace
        return workspace.copy(lists = workspace.lists + clean)
    }

    fun removeVariable(workspace: Workspace, name: String): Workspace =
        workspace.copy(variables = workspace.variables.filterNot { it == name })

    fun removeList(workspace: Workspace, name: String): Workspace =
        workspace.copy(lists = workspace.lists.filterNot { it == name })

    /** Drops scripts that no longer hold any blocks. */
    fun normalize(workspace: Workspace): Workspace =
        workspace.copy(scripts = workspace.scripts.filter { it.blocks.isNotEmpty() })

    /** Where in the program a block sits, or null when it lives in an expression slot. */
    data class SequencePosition(
        val scriptId: String,
        val ownerBlockId: String?,
        val bodyName: String?,
        val index: Int,
    )

    fun findSequenceOf(workspace: Workspace, blockId: String): SequencePosition? {
        workspace.scripts.forEach { script ->
            val found = locateInList(script.blocks, blockId, script.id, null, null)
            if (found != null) return found
        }
        return null
    }

    private fun locateInList(
        list: List<Block>,
        blockId: String,
        scriptId: String,
        ownerBlockId: String?,
        bodyName: String?,
    ): SequencePosition? {
        val index = list.indexOfFirst { it.id == blockId }
        if (index >= 0) return SequencePosition(scriptId, ownerBlockId, bodyName, index)
        // Only mouths hold sequences; expression slots never do, so there is no need to walk them.
        list.forEach { block ->
            block.bodies.forEach { (name, body) ->
                val found = locateInList(body, blockId, scriptId, block.id, name)
                if (found != null) return found
            }
        }
        return null
    }

    private fun updateSequence(
        workspace: Workspace,
        position: SequencePosition,
        transform: (List<Block>) -> List<Block>,
    ): Workspace {
        val updated = if (position.ownerBlockId == null) {
            workspace.copy(
                scripts = workspace.scripts.map { script ->
                    if (script.id != position.scriptId) script else script.copy(blocks = transform(script.blocks))
                },
            )
        } else {
            transformBlock(workspace, position.ownerBlockId) { owner ->
                owner.withBody(position.bodyName!!, transform(owner.body(position.bodyName)))
            }
        }
        return normalize(updated)
    }

    private fun insertAt(list: List<Block>, index: Int, blocks: List<Block>): List<Block> {
        val at = index.coerceIn(0, list.size)
        return list.take(at) + blocks + list.drop(at)
    }

    private fun transformList(list: List<Block>, id: String, transform: (Block) -> Block): List<Block> =
        list.map { transformIn(it, id, transform) }

    private fun transformIn(block: Block, id: String, transform: (Block) -> Block): Block {
        if (block.id == id) return transform(block)
        var result = block
        if (block.inputs.isNotEmpty()) {
            result = result.copy(inputs = block.inputs.mapValues { (_, v) -> transformIn(v, id, transform) })
        }
        if (block.bodies.isNotEmpty()) {
            result = result.copy(bodies = block.bodies.mapValues { (_, v) -> transformList(v, id, transform) })
        }
        return result
    }

    private fun removeFromList(
        list: List<Block>,
        id: String,
        takeFollowing: Boolean,
    ): Pair<List<Block>, List<Block>>? {
        val index = list.indexOfFirst { it.id == id }
        if (index >= 0) {
            val removed = if (takeFollowing) list.drop(index) else listOf(list[index])
            val remaining = if (takeFollowing) list.take(index) else list.take(index) + list.drop(index + 1)
            return remaining to removed
        }
        list.forEachIndexed { i, block ->
            val inner = removeFromBlock(block, id, takeFollowing) ?: return@forEachIndexed
            val updated = list.toMutableList().also { it[i] = inner.first }
            return updated to inner.second
        }
        return null
    }

    private fun removeFromBlock(block: Block, id: String, takeFollowing: Boolean): Pair<Block, List<Block>>? {
        block.inputs.forEach { (slot, child) ->
            if (child.id == id) return block.withInput(slot, null) to listOf(child)
            val inner = removeFromBlock(child, id, takeFollowing)
            if (inner != null) return block.withInput(slot, inner.first) to inner.second
        }
        block.bodies.forEach { (name, body) ->
            val result = removeFromList(body, id, takeFollowing)
            if (result != null) return block.withBody(name, result.first) to result.second
        }
        return null
    }
}
