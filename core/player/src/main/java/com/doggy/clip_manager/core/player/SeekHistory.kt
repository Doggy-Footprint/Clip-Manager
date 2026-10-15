package com.doggy.clip_manager.core.player

class SeekHistory(private val capacity: Int = 5) {
    private val backStack = ArrayDeque<Long>()
    private val forwardStack = ArrayDeque<Long>()

    val canBack: Boolean get() = backStack.isNotEmpty()
    val canForward: Boolean get() = forwardStack.isNotEmpty()

    fun record(from: Long) {
        push(backStack, from)
        forwardStack.clear()
    }

    fun back(current: Long): Long? {
        val target = backStack.removeLastOrNull() ?: return null
        push(forwardStack, current)
        return target
    }

    fun forward(current: Long): Long? {
        val target = forwardStack.removeLastOrNull() ?: return null
        push(backStack, current)
        return target
    }

    private fun push(stack: ArrayDeque<Long>, value: Long) {
        stack.addLast(value)
        while (stack.size > capacity) stack.removeFirst()
    }
}

/** A slider tap reports a single value change before the gesture ends; a drag reports several. */
fun isTapSeek(valueChangeCount: Int): Boolean = valueChangeCount == 1
