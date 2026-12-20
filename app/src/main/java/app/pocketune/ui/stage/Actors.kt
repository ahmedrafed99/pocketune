package app.pocketune.ui.stage

import android.graphics.Bitmap
import app.pocketune.ui.Pose

/** Something on the stage, in stage units (360 wide, 720 high). */
open class Actor(var x: Float, var y: Float) {
    var scale = 1f
    var rotation = 0f
    var alpha = 1f
}

class Card(var file: String, var title: String, var artist: String, x: Float, y: Float) : Actor(x, y) {
    var cover: Bitmap? = null
    var glow = 0f
    /** Download progress from 0 to 1; negative hides the ring. */
    var ring = -1f
    /** The link it is being downloaded from, while it is. */
    var link: String? = null
    var carried = false
}

class Folder(val id: String, var name: String, x: Float, y: Float) : Actor(x, y) {
    var count = 0
    var open = 0f
    var bump = 0f
}

class Hero(x: Float, y: Float) : Actor(x, y) {
    val pose = Pose()
}

class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, val radius: Float) {
    var life = 1f
}

/** A [Move] of one of an actor's numbers. */
fun Actor.toX(value: Float, ease: Ease = smooth) = Move({ x }, { x = it }, { value }, ease)
fun Actor.toY(value: Float, ease: Ease = smooth, arc: Float = 0f) = Move({ y }, { y = it }, { value }, ease, arc)
fun Actor.toScale(value: Float, ease: Ease = smooth) = Move({ scale }, { scale = it }, { value }, ease)
fun Actor.toRotation(value: Float) = Move({ rotation }, { rotation = it }, { value })
fun Card.toGlow(value: Float) = Move({ glow }, { glow = it }, { value })
fun Folder.toOpen(value: Float) = Move({ open }, { open = it }, { value }, springy)
fun Folder.toBump(value: Float) = Move({ bump }, { bump = it }, { value })
fun Pose.toWalk(value: Float) = Move({ walk }, { walk = it }, { value })
fun Pose.toLift(value: Float) = Move({ lift }, { lift = it }, { value }, springy)
fun Pose.toSquash(value: Float) = Move({ squash }, { squash = it }, { value })
