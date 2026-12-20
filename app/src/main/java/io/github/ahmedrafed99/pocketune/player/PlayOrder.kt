package io.github.ahmedrafed99.pocketune.player

enum class Repeat { OFF, ALL, ONE }

/** Which song comes before or after another. Shuffle keeps one stable random order. */
class PlayOrder {
    private var shuffled: List<String> = emptyList()

    fun reshuffle() { shuffled = emptyList() }

    fun step(files: List<String>, current: String?, by: Int, shuffle: Boolean, wrap: Boolean): String? {
        if (files.isEmpty()) return null
        val order = if (!shuffle) files else {
            if (shuffled.size != files.size || !shuffled.containsAll(files)) shuffled = files.shuffled()
            shuffled
        }
        val at = order.indexOf(current)
        if (at < 0) return order.first()
        val to = at + by
        return if (wrap) order[Math.floorMod(to, order.size)] else order.getOrNull(to)
    }
}
