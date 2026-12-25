package com.doggy.clip_manager.feature.videoplayer

internal sealed interface AbRepeat {
    data object Off : AbRepeat

    data object Unmarked : AbRepeat

    data class From(val aMs: Long) : AbRepeat

    data class Range(val aMs: Long, val bMs: Long) : AbRepeat {
        init {
            require(bMs > aMs) { "B must be after A, was $aMs..$bMs" }
        }
    }
}

internal val AbRepeat.pointA: Long?
    get() = when (this) {
        AbRepeat.Off, AbRepeat.Unmarked -> null
        is AbRepeat.From -> aMs
        is AbRepeat.Range -> aMs
    }

internal val AbRepeat.pointB: Long? get() = (this as? AbRepeat.Range)?.bMs

internal fun AbRepeat.canMarkB(positionMs: Long): Boolean = pointA.let { a -> a != null && positionMs > a }

internal fun AbRepeat.markA(positionMs: Long): AbRepeat =
    if (this is AbRepeat.Range && positionMs < bMs) copy(aMs = positionMs) else AbRepeat.From(positionMs)

internal fun AbRepeat.markB(positionMs: Long): AbRepeat {
    val a = pointA
    return if (a != null && positionMs > a) AbRepeat.Range(a, positionMs) else this
}
