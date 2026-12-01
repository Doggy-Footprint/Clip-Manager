package com.doggy.clip_manager.core.model

data class ImageSource(val uri: String)

data class ImageAsset(val source: ImageSource, val displayName: String)
