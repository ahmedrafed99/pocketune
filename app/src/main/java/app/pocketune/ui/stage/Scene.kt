package app.pocketune.ui.stage

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/** Who is on the stage and what each [Act] looks like. */
class Scene(private val cast: Cast) {
    /** Where actors get their names, pictures and progress from. */
    interface Cast {
        fun card(file: String, x: Float, y: Float): Card
        fun folderName(id: String): String
        fun folderCount(id: String): Int
    }

    val timeline = Timeline()
    val cards = mutableListOf<Card>()
    val folders = mutableListOf<Folder>()
    val sparks = mutableListOf<Spark>()
    val hero = Hero(HOME_X, HOME_Y)

    fun reset() {
        timeline.clear()
        cards.clear()
        folders.clear()
        sparks.clear()
        hero.x = HOME_X
        hero.y = HOME_Y
        with(hero.pose) { walk = 0f; lift = 0f; squash = 0f; happy = 0f; look = 0f }
    }

    fun play(act: Act) {
        timeline.run { hero.pose.happy = 0f }
        when (act) {
            is Act.Downloading -> download(act.url)
            is Act.Arrived -> arrive(act.file)
            is Act.Renamed -> rename(act)
            is Act.Opened -> open(act.id)
            is Act.Relabelled -> relabel(act.id)
            is Act.Added -> add(act.id, act.files)
            is Act.Removed -> remove(act.id, act.files)
            is Act.Closed -> close(act.id)
        }
    }

    /** A little hop of joy, when there is nothing left to do. */
    fun celebrate() {
        walk(HOME_X, 430f)
        timeline.run {
            hero.pose.happy = 1f
            folders.forEach { burst(it.x, it.y) }
        }
        hop(80f)
        hop(50f)
    }

    fun burst(x: Float, y: Float, count: Int = 14) = repeat(count) {
        val angle = it * 2 * PI.toFloat() / count + Random.nextFloat()
        val speed = 40 + Random.nextFloat() * 90
        sparks += Spark(x, y, cos(angle) * speed, sin(angle) * speed - 40, 1.5f + Random.nextFloat() * 2.5f)
    }

    // --- the acts

    private fun download(url: String) {
        val card = Card("", "Downloading…", "", CENTRE, -60f).also { it.ring = 0f; it.link = url }
        timeline.run { place(card) }
        walk(CENTRE, 520f)
        timeline.then(700, card.toY(SLOT_Y, springy), hero.pose.toLift(1f))
        timeline.then(200, hero.pose.toLift(0f))
    }

    private fun arrive(file: String) {
        val card = cast.card(file, CENTRE, -60f)
        timeline.run {
            // The card that was downloading becomes the song.
            val waiting = cards.firstOrNull { it.file.isEmpty() }
            if (waiting != null) {
                waiting.file = card.file
                waiting.title = card.title
                waiting.artist = card.artist
                waiting.cover = card.cover
                waiting.link = null
                waiting.ring = -1f
                burst(waiting.x + 130, waiting.y)
            } else if (cards.none { it.file == file }) {
                place(card)
                card.y = slot(cards.size - 1)
                card.scale = 0f
            }
        }
        lateinit var shown: Card
        timeline.run { shown = cards.first { it.file == file } }
        timeline.then(350, Move({ shown.scale }, { shown.scale = it }, { 1f }, springy), hero.pose.toSquash(0f))
        hop(30f)
    }

    private fun rename(act: Act.Renamed) {
        val card = summon(act.file)
        timeline.run { card().title = act.from }
        walkTo { 300f to card().y + 66 }
        timeline.then(250, Move({ card().glow }, { card().glow = it }, { 1f }))
        timeline.then(900, during = { t ->
            val done = (t * act.to.length).toInt()
            val length = (act.from.length + (act.to.length - act.from.length) * t).toInt()
            card().title = act.to.take(done) +
                String(CharArray((length - done).coerceAtLeast(0)) { LETTERS.random() })
        })
        timeline.run {
            card().title = act.to
            burst(card().x, card().y, 18)
        }
        hop(28f)
        timeline.then(250, Move({ card().glow }, { card().glow = it }, { 0f }))
    }

    private fun open(id: String) {
        val folder = folderFor(id)
        walk(CENTRE, 250f)
        timeline.run { folder().count = 0 }
        timeline.then(500, Move({ folder().scale }, { folder().scale = it }, { 1f }, springy), hero.pose.toLift(1f)) {
            folder().scale = 0f
            burst(folder().x, folder().y, 20)
        }
        timeline.then(200, hero.pose.toLift(0f))
    }

    private fun relabel(id: String) {
        val folder = folderFor(id)
        walkTo { folder().x to 242f }
        timeline.run {
            folder().name = cast.folderName(id)
            burst(folder().x, folder().y)
        }
        hop(28f)
    }

    private fun add(id: String, files: List<String>) {
        val folder = folderFor(id)
        timeline.run { folder().count = (cast.folderCount(id) - files.size).coerceAtLeast(0) }
        files.take(CARRIED).forEach { carry(it, folder) }
        // The rest go in one armful, so a big batch doesn't take all day.
        if (files.size > CARRIED) timeline.run { gulp(folder(), files.size - CARRIED) }
    }

    private fun carry(file: String, folder: () -> Folder) {
        val card = summon(file)
        walkTo { (card().x + 60).coerceIn(60f, 300f) to card().y + 66 }
        timeline.run { card().carried = true }
        timeline.then(
            260, hero.pose.toLift(1f),
            Move({ card().x }, { card().x = it }, { hero.x }, springy),
            Move({ card().y }, { card().y = it }, { hero.y - 52 }, springy),
            Move({ card().scale }, { card().scale = it }, { 0.42f }),
        )
        val beside = { folder().x + if (folder().x < CENTRE) 40 else -40 }
        timeline.then(
            520, Move({ hero.x }, { hero.x = it }, beside), hero.toY(242f), hero.pose.toWalk(1f),
            Move({ card().x }, { card().x = it }, beside), Move({ card().y }, { card().y = it }, { 190f }),
        )
        timeline.then(
            180, hero.pose.toWalk(0f), hero.pose.toSquash(0.7f),
            Move({ folder().open }, { folder().open = it }, { 1f }, springy),
        )
        timeline.then(
            380, hero.pose.toSquash(0f), hero.pose.toLift(0f),
            Move({ card().x }, { card().x = it }, { folder().x }),
            Move({ card().y }, { card().y = it }, { folder().y - 16 }, arc = 70f),
            Move({ card().scale }, { card().scale = it }, { 0.12f }),
            Move({ card().rotation }, { card().rotation = it }, { if (folder().x < CENTRE) -180f else 180f }),
        )
        timeline.run {
            cards.remove(card())
            gulp(folder(), 1)
        }
        timeline.then(220, Move({ folder().open }, { folder().open = it }, { 0f }), Move({ folder().bump }, { folder().bump = it }, { 0f }))
    }

    private fun remove(id: String, files: List<String>) {
        val folder = folderFor(id)
        walkTo { folder().x to 242f }
        files.take(CARRIED).forEach { file ->
            val card = cast.card(file, 0f, 0f)
            timeline.then(200, Move({ folder().open }, { folder().open = it }, { 1f }, springy)) {
                cards.removeAll { it.file == file }
                place(card)
                card.x = folder().x
                card.y = folder().y
                card.scale = 0.12f
                folder().count = (folder().count - 1).coerceAtLeast(0)
            }
            timeline.then(
                520, card.toX(CENTRE), Move({ card.y }, { card.y = it }, { slot(cards.indexOf(card)) }, arc = 110f),
                card.toScale(1f), Move({ card.rotation }, { card.rotation = it }, { 0f }),
            ) { card.rotation = -360f }
            timeline.then(150, Move({ folder().open }, { folder().open = it }, { 0f }))
        }
        timeline.run { folder().count = cast.folderCount(id) }
    }

    private fun close(id: String) {
        val folder = folderFor(id)
        walkTo { folder().x to 242f }
        timeline.then(300, Move({ folder().scale }, { folder().scale = it }, { 0f }), hero.pose.toSquash(0.6f)) {
            burst(folder().x, folder().y, 24)
        }
        timeline.run { folders.remove(folder()) }
        timeline.then(200, hero.pose.toSquash(0f))
    }

    // --- helpers

    private fun slot(index: Int) = SLOT_Y + index.coerceIn(0, SLOTS - 1) * 68

    /** Puts a card in the list, making room by dropping the oldest one. */
    private fun place(card: Card) {
        if (cards.size >= SLOTS) {
            cards.removeAt(0)
            cards.forEachIndexed { i, other -> other.y = slot(i) }
        }
        cards += card
    }

    /** The card of [file], brought on stage when its turn comes if it isn't there. */
    private fun summon(file: String): () -> Card {
        val spare = cast.card(file, CENTRE, 0f)
        lateinit var chosen: Card
        timeline.run {
            chosen = cards.firstOrNull { it.file == file } ?: spare.also {
                place(it)
                it.y = slot(cards.size - 1)
                it.scale = 0f
            }
        }
        timeline.then(220, Move({ chosen.scale }, { chosen.scale = it }, { 1f }, springy))
        return { chosen }
    }

    /** The folder of a playlist, brought on stage when its turn comes. Two fit at a time. */
    private fun folderFor(id: String): () -> Folder {
        lateinit var chosen: Folder
        timeline.run {
            chosen = folders.firstOrNull { it.id == id } ?: run {
                if (folders.size >= 2) folders.removeAt(0)
                val x = if (folders.none { it.x < CENTRE }) 100f else 260f
                Folder(id, cast.folderName(id), x, 116f).also {
                    it.count = cast.folderCount(id)
                    folders += it
                }
            }
        }
        return { chosen }
    }

    private fun gulp(folder: Folder, songs: Int) {
        folder.count += songs
        folder.bump = 1f
        burst(folder.x, folder.y - 30, 10)
    }

    private fun walk(x: Float, y: Float) = walkTo { x to y }

    private fun walkTo(target: () -> Pair<Float, Float>) {
        var to = 0f to 0f
        timeline.then(90, hero.pose.toWalk(1f)) {
            to = target()
            hero.pose.look = sign(to.first - hero.x)
        }
        var fromX = 0f
        var fromY = 0f
        timeline.then(380, during = { t ->
            // Long walks and short ones take the same time: he scurries.
            val e = smooth(t)
            hero.x = fromX + (to.first - fromX) * e
            hero.y = fromY + (to.second - fromY) * e
            if (abs(hypot(to.first - fromX, to.second - fromY)) < 1) hero.pose.walk = 0f
        }) {
            fromX = hero.x
            fromY = hero.y
        }
        timeline.then(90, hero.pose.toWalk(0f)) { hero.pose.look = 0f }
    }

    private fun hop(height: Float) {
        var ground = 0f
        timeline.then(100, hero.pose.toSquash(1f)) { ground = hero.y }
        timeline.then(200, Move({ hero.y }, { hero.y = it }, { ground - height }), hero.pose.toSquash(-0.6f))
        timeline.then(180, Move({ hero.y }, { hero.y = it }, { ground }, { it * it }))
        timeline.then(70, hero.pose.toSquash(0.8f))
        timeline.then(140, hero.pose.toSquash(0f))
    }

    private companion object {
        const val CENTRE = 180f
        const val HOME_X = 290f
        const val HOME_Y = 560f
        const val SLOT_Y = 200f
        const val SLOTS = 4
        const val CARRIED = 5
        const val LETTERS = "abcdefghikmnoprstuv"
    }
}
