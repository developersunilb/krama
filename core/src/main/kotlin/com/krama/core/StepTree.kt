package com.krama.core

/** A position in the step tree: insert at [index] inside [parentId] (null = top level). */
data class Slot(val parentId: String?, val index: Int)

/** A row as displayed in the builder workspace. */
sealed class BuilderRow {
    abstract val key: String
    abstract val depth: Int

    /** The slot that a drop placed just above this row would insert into. */
    abstract val slotBefore: Slot

    data class StepRow(
        val step: Step,
        override val depth: Int,
        val parentId: String?,
        val index: Int,
        val siblingCount: Int,
    ) : BuilderRow() {
        override val key: String get() = "s:${step.id}"
        override val slotBefore: Slot get() = Slot(parentId, index)
    }

    /** Closing row of a REPEAT group; dropping above it appends into the group. */
    data class GroupEnd(
        val group: Step,
        override val depth: Int,
    ) : BuilderRow() {
        override val key: String get() = "e:${group.id}"
        override val slotBefore: Slot get() = Slot(group.id, group.children.size)
    }
}

/**
 * Pure, immutable operations on the step tree used by the builder (insert, move,
 * duplicate, delete, nesting rules). Every operation returns a new list.
 */
object StepTree {

    fun all(steps: List<Step>): List<Step> {
        val out = ArrayList<Step>()
        fun walk(list: List<Step>) {
            for (s in list) {
                out += s
                walk(s.children)
            }
        }
        walk(steps)
        return out
    }

    fun find(steps: List<Step>, id: String): Step? = all(steps).firstOrNull { it.id == id }

    /** Id of the group that directly contains [id], null when it is top level or missing. */
    fun parentOf(steps: List<Step>, id: String): String? {
        for (s in all(steps)) if (s.children.any { it.id == id }) return s.id
        return null
    }

    /** Depth of the container [parentId]: top level = 0, inside one group = 1, ... */
    fun containerDepth(steps: List<Step>, parentId: String?): Int {
        var depth = 0
        var current = parentId
        while (current != null) {
            depth++
            current = parentOf(steps, current)
        }
        return depth
    }

    /** Number of nested REPEAT levels in [step] itself (a plain step = 0, a group = 1 + deepest child group). */
    fun groupHeight(step: Step): Int =
        if (step.type != StepType.REPEAT) 0 else 1 + (step.children.maxOfOrNull { groupHeight(it) } ?: 0)

    fun isInSubtree(root: Step, id: String): Boolean =
        root.id == id || root.children.any { isInSubtree(it, id) }

    /** Can [step] be placed into [slot] without exceeding [Limits.MAX_GROUP_DEPTH]? */
    fun canPlace(steps: List<Step>, step: Step, slot: Slot): Boolean {
        if (slot.parentId != null) {
            val parent = find(steps, slot.parentId) ?: return false
            if (parent.type != StepType.REPEAT) return false
            if (isInSubtree(step, slot.parentId)) return false
        }
        return containerDepth(steps, slot.parentId) + groupHeight(step) <= Limits.MAX_GROUP_DEPTH
    }

    fun insert(steps: List<Step>, slot: Slot, step: Step): List<Step> {
        if (slot.parentId == null) {
            val i = slot.index.coerceIn(0, steps.size)
            return steps.toMutableList().apply { add(i, step) }
        }
        return steps.map { s ->
            if (s.id == slot.parentId) {
                val i = slot.index.coerceIn(0, s.children.size)
                s.copy(children = s.children.toMutableList().apply { add(i, step) })
            } else if (s.children.isNotEmpty()) {
                s.copy(children = insert(s.children, slot, step))
            } else s
        }
    }

    fun remove(steps: List<Step>, id: String): List<Step> =
        steps.filter { it.id != id }.map { s ->
            if (s.children.isNotEmpty()) s.copy(children = remove(s.children, id)) else s
        }

    fun update(steps: List<Step>, id: String, transform: (Step) -> Step): List<Step> =
        steps.map { s ->
            when {
                s.id == id -> transform(s)
                s.children.isNotEmpty() -> s.copy(children = update(s.children, id, transform))
                else -> s
            }
        }

    /** Index of [id] inside its container. */
    fun indexInParent(steps: List<Step>, id: String): Int {
        val parent = parentOf(steps, id)
        val siblings = if (parent == null) steps else find(steps, parent)?.children ?: return -1
        return siblings.indexOfFirst { it.id == id }
    }

    /**
     * Moves step [id] into [target]. [target] is expressed in terms of the tree *before*
     * the move (as the builder computes it from what is on screen). Returns null when the
     * move is invalid (unknown id, dropping a group into itself, nesting too deep).
     */
    fun move(steps: List<Step>, id: String, target: Slot): List<Step>? {
        val step = find(steps, id) ?: return null
        if (!canPlace(steps, step, target)) return null
        val fromParent = parentOf(steps, id)
        val fromIndex = indexInParent(steps, id)
        var index = target.index
        if (fromParent == target.parentId && fromIndex < target.index) index -= 1
        if (fromParent == target.parentId && fromIndex == index) return steps // no-op
        return insert(remove(steps, id), Slot(target.parentId, index), step)
    }

    /** Moves a step one place up or down within its container. */
    fun nudge(steps: List<Step>, id: String, delta: Int): List<Step> {
        val parent = parentOf(steps, id)
        val from = indexInParent(steps, id)
        if (from < 0) return steps
        val siblings = if (parent == null) steps else find(steps, parent)!!.children
        val to = (from + delta).coerceIn(0, siblings.size - 1)
        if (to == from) return steps
        val step = siblings[from]
        return insert(remove(steps, id), Slot(parent, to), step)
    }

    /** Deep copy of [step] with fresh ids for it and all its descendants. */
    fun cloneWithNewIds(step: Step, newId: () -> String): Step =
        step.copy(id = newId(), children = step.children.map { cloneWithNewIds(it, newId) })

    /** Duplicates [id] (including any children) and places the copy right after the original. */
    fun duplicate(steps: List<Step>, id: String, newId: () -> String): Pair<List<Step>, String?> {
        val step = find(steps, id) ?: return steps to null
        val copy = cloneWithNewIds(step, newId)
        val parent = parentOf(steps, id)
        val index = indexInParent(steps, id)
        return insert(steps, Slot(parent, index + 1), copy) to copy.id
    }

    /** Flattens the tree into the rows displayed in the builder, in on-screen order. */
    fun rows(steps: List<Step>): List<BuilderRow> {
        val out = ArrayList<BuilderRow>()
        fun walk(list: List<Step>, depth: Int, parent: String?) {
            list.forEachIndexed { i, s ->
                out += BuilderRow.StepRow(s, depth, parent, i, list.size)
                if (s.type == StepType.REPEAT) {
                    walk(s.children, depth + 1, s.id)
                    out += BuilderRow.GroupEnd(s, depth + 1)
                }
            }
        }
        walk(steps, 0, null)
        return out
    }

    /** Ids of every step in the subtree rooted at [id] (inclusive). */
    fun subtreeIds(steps: List<Step>, id: String): Set<String> {
        val root = find(steps, id) ?: return emptySet()
        return all(listOf(root)).map { it.id }.toSet()
    }
}
