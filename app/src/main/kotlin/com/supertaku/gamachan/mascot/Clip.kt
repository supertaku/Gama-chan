package com.supertaku.gamachan.mascot

/**
 * His clips, as made by the scripts in art/mascot. Each has a file for each size in art/mascot/export, and a
 * still picture beside it. The two that change his size are named by [sizeChangeFile] instead.
 */
enum class Clip(val loops: Boolean = false) {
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
    ;

    fun file(size: MascotSize): String = "gama_${name.lowercase()}_${size.file}"
}

/** The clip that takes him from one size to the next one up or down. */
fun sizeChangeFile(from: MascotSize, to: MascotSize): String {
    val way = if (to > from) "rounder" else "slimmer"
    return "gama_${way}_${from.file}_to_${to.file}"
}

/** Where a clip is in the app's assets. */
fun clipAsset(file: String): String = "$file.webp"

/** The picture to show when the phone is set to show no animations. */
fun stillAsset(file: String): String = "${file}_still.webp"
