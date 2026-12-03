package com.doggy.clip_manager.core.model

import java.io.File

data class StorageVolume(val label: String, val root: File)

fun List<StorageVolume>.holding(file: File): StorageVolume? = firstOrNull { file.startsWith(it.root) }
