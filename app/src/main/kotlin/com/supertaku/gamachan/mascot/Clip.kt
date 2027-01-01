package com.supertaku.gamachan.mascot

/**
 * His clips, as made by the scripts in art/mascot. Each has a file for each size in art/mascot/export, and a
 * still picture beside it. The two that change his size are named by [sizeChangeFile] instead.
 */
enum class Clip(
    val loops: Boolean = false,
    /** The one size that has it. Null for a clip that every size has. */
    val only: MascotSize? = null,
) {
    IDLE(loops = true),
    LOOK_AROUND,
    ENTRY_LOGGED,
    POKED,
    COMFORTABLE,
    CAREFUL,
    BIG_PURCHASE,
    BILL_DUE,
    PAYDAY,
    MONEY_BACK,
    WELCOME_BACK,
    QUIET(loops = true),
    GOAL_REACHED,
    COIN_COUNT,
    SLEEPING(loops = true),
    BUDGET_LOW,
    BILL_PAID,
    LOAN_DONE,
    DIZZY,
    SQUISH,
    MORNING,
    DROWSY,
    WATCH,

    // What he does by himself while nothing happens. Each size has its own.
    SIGH(only = MascotSize.SLIM),
    MOTH(only = MascotSize.SLIM),
    ONE_COIN(only = MascotSize.SLIM),
    HUM(only = MascotSize.NORMAL),
    STRETCH(only = MascotSize.NORMAL),
    BOUNCE(only = MascotSize.ROUND),
    JINGLE(only = MascotSize.ROUND),
    STRUT(only = MascotSize.ROUND),
    ;

    val sizes: List<MascotSize> get() = listOfNotNull(only).ifEmpty { MascotSize.entries }

    fun file(size: MascotSize): String = "gama_${name.lowercase()}_${size.file}"
}

/** What he may do by himself at this size. A moth flies out of him only where he may joke. */
fun MascotSize.fidgets(jokes: Boolean): List<Clip> = Clip.entries.filter { it.only == this && (jokes || it != Clip.MOTH) } +
    if (this == MascotSize.NORMAL) listOf(Clip.LOOK_AROUND) else emptyList()

/** The clip that takes him from one size to the next one up or down. */
fun sizeChangeFile(from: MascotSize, to: MascotSize): String {
    val way = if (to > from) "rounder" else "slimmer"
    return "gama_${way}_${from.file}_to_${to.file}"
}

/** Where a clip is in the app's assets. */
fun clipAsset(file: String): String = "$file.webp"

/** The picture to show when the phone is set to show no animations. */
fun stillAsset(file: String): String = "${file}_still.webp"
