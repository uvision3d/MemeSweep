package com.uvision3d.memesweep.data

import kotlin.random.Random

/**
 * Findet Gruppen fast gleicher Bilder und Serien – nur aus den gespeicherten Fingerabdrücken
 * und Zeitstempeln, ohne die Bilder erneut zu laden.
 */
object Groups {

    /** Ab dieser Ähnlichkeit (Kosinus) gelten zwei Bilder als "fast gleich". */
    const val SIMILAR = 0.95f
    /** Ab hier praktisch identisch → Kopie wird vorausgewählt. */
    const val IDENTICAL = 0.985f

    // Trefferquote pro Paar: Kosinus 0,95 → ~95 %, Kosinus 0,985 → ~99,6 %.
    private const val BITS = 9
    private const val TABLES = 6
    private const val MAX_BUCKET = 1500

    /**
     * Gruppen ähnlicher Bilder (Indizes in [embeddings]), jede Gruppe ≥ 2 Bilder.
     *
     * Statt alle Paare zu vergleichen (bei 20.000 Bildern 200 Mio.), werden die Fingerabdrücke
     * per Locality-Sensitive Hashing (zufällige Hyperebenen) in Fächer sortiert; verglichen wird
     * nur innerhalb eines Fachs. Mehrere Tabellen, damit kaum Paare durchrutschen.
     */
    fun similar(embeddings: List<FloatArray>): List<List<Int>> {
        if (embeddings.size < 2) return emptyList()
        val dim = embeddings.first().size
        val rnd = Random(42)
        val uf = UnionFind(embeddings.size)

        repeat(TABLES) {
            val planes = Array(BITS) { FloatArray(dim) { rnd.nextFloat() * 2 - 1 } }
            val buckets = HashMap<Int, MutableList<Int>>()
            embeddings.forEachIndexed { i, e ->
                var h = 0
                for (b in 0 until BITS) if (Vec.dot(planes[b], e) > 0) h = h or (1 shl b)
                buckets.getOrPut(h) { mutableListOf() } += i
            }
            for (bucket in buckets.values) {
                val members = if (bucket.size > MAX_BUCKET) bucket.subList(0, MAX_BUCKET) else bucket
                for (a in members.indices) for (b in a + 1 until members.size) {
                    val i = members[a]
                    val j = members[b]
                    if (uf.find(i) != uf.find(j) && Vec.dot(embeddings[i], embeddings[j]) >= SIMILAR) uf.union(i, j)
                }
            }
        }
        return embeddings.indices.groupBy { uf.find(it) }.values.filter { it.size >= 2 }
    }

    /** Zeitlich zusammenhängende Läufe: Abstand ≤ [maxGapMs], mindestens [minSize] Bilder. */
    fun runs(items: List<MediaItem>, maxGapMs: Long, minSize: Int): List<List<MediaItem>> {
        val sorted = items.sortedBy { it.timestampMs }
        val result = mutableListOf<List<MediaItem>>()
        var current = mutableListOf<MediaItem>()
        for (item in sorted) {
            if (current.isNotEmpty() && item.timestampMs - current.last().timestampMs > maxGapMs) {
                if (current.size >= minSize) result += current
                current = mutableListOf()
            }
            current += item
        }
        if (current.size >= minSize) result += current
        return result
    }

    /** "Bestes" Bild einer Gruppe: meiste Pixel, dann größte Datei (mehr Details/schärfer). */
    fun best(items: List<MediaItem>): MediaItem =
        items.maxWith(compareBy<MediaItem>({ it.width.toLong() * it.height }, { it.sizeBytes }))

    private class UnionFind(n: Int) {
        private val parent = IntArray(n) { it }
        fun find(x: Int): Int {
            var r = x
            while (parent[r] != r) r = parent[r]
            var c = x
            while (parent[c] != r) { val next = parent[c]; parent[c] = r; c = next }
            return r
        }
        fun union(a: Int, b: Int) {
            parent[find(a)] = find(b)
        }
    }
}
