package com.doggy.clip_manager.core.ui

import java.math.BigDecimal
import java.math.RoundingMode

enum class SizeUnit { MB, GB }

data class SizeText(val value: String, val unit: SizeUnit)

private const val MIB = 1024L * 1024L
private const val GIB = MIB * 1024L

fun formatSize(bytes: Long): SizeText {
    val (divisor, unit) = if (bytes >= GIB) GIB to SizeUnit.GB else MIB to SizeUnit.MB
    // BigDecimal keeps HALF_UP exact; Double division would misround values such as 1.05 MiB.
    val value = BigDecimal(bytes).divide(BigDecimal(divisor), 1, RoundingMode.HALF_UP)
    return SizeText(value.toPlainString(), unit)
}
