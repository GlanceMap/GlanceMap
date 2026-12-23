package com.glancemap.glancemapcompanionapp.discovery.bavaria

/** The pieces of one published trail put together. */
internal class JoinedWalk(
    /** One line when the trail is one walk from start to end; else as many as it takes. */
    val lines: List<PlanarLine>,
    /** Where three or more of its paths meet. A walk has few, a network of paths has very many. */
    val junctions: Int,
)

/**
 * Joins the pieces where they touch, each walked once. A round walk often comes with a short path to it: the walk then
 * starts at the outer end of that path, goes round and returns on it. Pieces that cannot be walked in one go stay
 * several lines, as nothing tells which way the walk is meant to go.
 */
internal fun joinPieces(pieces: List<PlanarLine>): JoinedWalk {
    if (pieces.size == 1) return JoinedWalk(pieces, junctions = 0)
    val edges = pieces.cutWhereTheyTouch()
    val groups = edges.connected()
    return JoinedWalk(
        lines = groups.flatMap { WalkGraph(it).lines() },
        junctions = edges.degrees().count { it.value > 2 },
    )
}

/** Points of two pieces meet when they are the same to a tenth of a metre; the data repeats them exactly. */
private data class Node(
    val east: Long,
    val north: Long,
)

private fun PlanarLine.node(index: Int) = Node(Math.round(easts[index] * 10), Math.round(norths[index] * 10))

private class Edge(
    val line: PlanarLine,
) {
    val from = line.node(0)
    val to = line.node(line.lastIndex)

    fun other(node: Node) = if (node == from) to else from
}

private fun List<Edge>.degrees(): Map<Node, Int> = flatMap { listOf(it.from, it.to) }.groupingBy { it }.eachCount()

private fun List<PlanarLine>.cutWhereTheyTouch(): List<Edge> {
    val ends = flatMap { listOf(it.node(0), it.node(it.lastIndex)) }.toSet()
    return flatMap { line ->
        val cuts = listOf(0) + (1 until line.lastIndex).filter { line.node(it) in ends } + line.lastIndex
        cuts.zipWithNext { from, to -> Edge(line.part(from, to)) }.filter { it.from != it.to || it.line.size > 2 }
    }
}

/** The edges in groups that hang together, in the order they first appear. */
private fun List<Edge>.connected(): List<List<Edge>> {
    val parents = mutableMapOf<Node, Node>()

    fun root(node: Node): Node {
        var at = node
        while (true) {
            val parent = parents[at] ?: return at
            // Halves the way for the next search.
            parents[parent]?.let { parents[at] = it }
            at = parent
        }
    }
    forEach { edge ->
        val from = root(edge.from)
        val to = root(edge.to)
        if (from != to) parents[to] = from
    }
    return groupBy { root(it.from) }.values.toList()
}

/** Edges that hang together, and the fewest lines that walk each of them once. */
private class WalkGraph(
    edges: List<Edge>,
) {
    /** Where a walk has to start or end, loose ends first. */
    private val odd =
        edges
            .degrees()
            .filterValues { it % 2 == 1 }
            .entries
            .sortedBy { it.value }
            .map { it.key }
    private val access = if (odd.size == 2) accessPath(edges) else emptyList()
    private val edges = edges + access

    fun lines(): List<PlanarLine> {
        val open = if (access.isEmpty()) odd else emptyList()
        // Links that are not on the ground let one round pass everything; the walk is cut there afterwards.
        val links = open.drop(2).chunked(2)
        val start = open.firstOrNull() ?: access.firstOrNull()?.let { outerEnd() } ?: edges.first().from
        return walk(start, links).splitAtLinks()
    }

    private fun outerEnd(): Node = odd.first { node -> edges.count { it.from == node || it.to == node } == 2 }

    /** The single path from a loose end to a loop at least twice as long, or nothing. */
    private fun accessPath(edges: List<Edge>): List<Edge> {
        val touching = mutableMapOf<Node, MutableList<Edge>>()
        edges.forEach { edge -> setOf(edge.from, edge.to).forEach { touching.getOrPut(it, ::mutableListOf) += edge } }
        val outer = odd.singleOrNull { touching.getValue(it).size == 1 && !touching.getValue(it).single().isRing() }
        val path = mutableListOf<Edge>()
        var node = outer
        while (node != null) {
            val next = touching.getValue(node).singleOrNull { it !in path }
            node = next?.takeUnless { it.isRing() }?.also { path += it }?.other(node)
            if (node in odd) node = null
        }
        val meters = path.sumOf { it.line.lengthMeters }
        return if (meters <= (edges.sumOf { it.line.lengthMeters } - meters) / 2) path else emptyList()
    }

    private fun Edge.isRing() = from == to

    /** A walk over every edge; a null line is a link. */
    private fun walk(
        start: Node,
        links: List<List<Node>>,
    ): List<PlanarLine?> {
        val steps = edges.map { Step(it.from, it.to, it.line) } + links.map { (from, to) -> Step(from, to, null) }
        return RoundOfSteps(steps).from(start)
    }
}

private class Step(
    val from: Node,
    val to: Node,
    val line: PlanarLine?,
) {
    fun endingAt(node: Node) = if (node == to) line else line?.reversed()
}

/** Hierholzer's way to take every step once: go on until stuck, then add the rounds that were passed by. */
private class RoundOfSteps(
    private val steps: List<Step>,
) {
    private val used = BooleanArray(steps.size)
    private val at = mutableMapOf<Node, ArrayDeque<Int>>()

    init {
        steps.forEachIndexed { index, step ->
            at.getOrPut(step.from, ::ArrayDeque) += index
            at.getOrPut(step.to, ::ArrayDeque) += index
        }
    }

    fun from(start: Node): List<PlanarLine?> {
        val pending = ArrayDeque(listOf<Pair<Node, Step?>>(start to null))
        val walked = mutableListOf<PlanarLine?>()
        while (pending.isNotEmpty()) {
            val (node, arrival) = pending.last()
            val next = takeStepFrom(node)
            if (next != null) {
                pending += (if (next.from == node) next.to else next.from) to next
            } else {
                pending.removeLast()
                if (arrival != null) walked += arrival.endingAt(node)
            }
        }
        return walked.reversed()
    }

    private fun takeStepFrom(node: Node): Step? {
        val choices = at.getValue(node)
        while (choices.isNotEmpty() && used[choices.first()]) choices.removeFirst()
        val index = choices.removeFirstOrNull() ?: return null
        used[index] = true
        return steps[index]
    }
}

private fun List<PlanarLine?>.splitAtLinks(): List<PlanarLine> {
    val lines = mutableListOf(mutableListOf<PlanarLine>())
    forEach { if (it == null) lines += mutableListOf<PlanarLine>() else lines.last() += it }
    return lines.filter { it.isNotEmpty() }.map { it.joined() }
}
