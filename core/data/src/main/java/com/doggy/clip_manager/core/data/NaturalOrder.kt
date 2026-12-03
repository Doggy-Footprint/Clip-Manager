package com.doggy.clip_manager.core.data

internal object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (isDigit(a[i]) && isDigit(b[j])) {
                val endA = digitsEnd(a, i)
                val endB = digitsEnd(b, j)
                val byNumber = compareNumbers(a.substring(i, endA), b.substring(j, endB))
                if (byNumber != 0) return byNumber
                i = endA
                j = endB
            } else {
                val byChar = a[i].lowercaseChar().compareTo(b[j].lowercaseChar())
                if (byChar != 0) return byChar
                i++
                j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }

    private fun isDigit(c: Char): Boolean = c in '0'..'9'

    private fun digitsEnd(s: String, start: Int): Int {
        var end = start
        while (end < s.length && isDigit(s[end])) end++
        return end
    }

    private fun compareNumbers(x: String, y: String): Int {
        val a = x.trimStart('0')
        val b = y.trimStart('0')
        return if (a.length != b.length) a.length.compareTo(b.length) else a.compareTo(b)
    }
}
