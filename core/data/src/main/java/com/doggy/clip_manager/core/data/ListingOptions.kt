package com.doggy.clip_manager.core.data

enum class SortKey { NAME, DATE, SIZE, TYPE }

data class ListingOptions(
    val sort: SortKey = SortKey.NAME,
    val descending: Boolean = false,
    val showHidden: Boolean = false,
)
