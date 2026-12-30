package com.supertaku.gamachan.mascot

/**
 * What he is doing: one clip at a time, and what comes after it. Plain rules, with no pictures.
 *
 * A clip that plays once starts and ends in the resting pose, so it is never cut short: what is asked for
 * meanwhile waits its turn. A loop makes way at once.
 */
data class Stage(
    /** The size he has now, whatever the money calls for. */
    val size: MascotSize,
    /** The loop he goes back to. */
    val rest: Clip = Clip.IDLE,
    val playing: Clip = rest,
    /** The size he is turning into. While it is there, that clip plays and not [playing]. */
    val turning: MascotSize? = null,
    /** The size to end up with. */
    val wanted: MascotSize = size,
    /** Plays after this one. Only the last one asked for is kept. */
    val waiting: Clip? = null,
    /** Goes up each time a clip starts, so that the same one can be played twice in a row. */
    val turn: Int = 0,
    /** Going to sleep or waking. That pose is not the resting one, so it has to fade. */
    val fades: Boolean = false,
) {
    val file: String get() = if (turning == null) playing.file(size) else sizeChangeFile(size, turning)
    val loops: Boolean get() = turning == null && playing.loops
    val asleep: Boolean get() = turning == null && playing == Clip.SLEEPING

    fun play(clip: Clip): Stage = when {
        // A tap wakes him, and the clip for that begins with him dozing off.
        asleep && clip == Clip.POKED -> start(Clip.WELCOME_BACK)
        loops -> start(clip)
        // Poking him again while he is still at it changes nothing.
        turning == null && clip == playing -> this
        else -> copy(waiting = clip)
    }

    /** Has him change to [size], one step at a time, before anything that is waiting. */
    fun resize(size: MascotSize): Stage {
        val next = copy(wanted = size)
        return if (loops && size != this.size) next.follow() else next
    }

    /** Has him rest in another loop from now on. */
    fun restIn(clip: Clip): Stage = when {
        clip == rest -> this
        loops -> copy(rest = clip).start(clip)
        else -> copy(rest = clip)
    }

    /** He dozes off, unless he is busy or has to be quiet. */
    fun doze(): Stage = if (turning == null && playing == Clip.IDLE) start(Clip.SLEEPING) else this

    /** The clip that started as [ended] is over. Anything about an earlier one is ignored. */
    fun ended(ended: Int): Stage {
        if (ended != turn || loops) return this
        val now = if (turning == null) this else copy(size = turning, turning = null)
        return now.follow()
    }

    // What comes next: his size first, then what waits, then rest.
    private fun follow(): Stage = when {
        wanted != size -> copy(turning = size.towards(wanted), playing = rest, turn = turn + 1, fades = asleep)
        waiting != null -> copy(waiting = null).start(waiting)
        else -> start(rest)
    }

    private fun start(clip: Clip): Stage = copy(
        playing = clip,
        turn = turn + 1,
        fades = asleep || clip == Clip.SLEEPING,
    )
}
