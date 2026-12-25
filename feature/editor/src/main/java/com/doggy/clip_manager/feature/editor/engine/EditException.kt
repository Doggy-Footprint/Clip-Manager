package com.doggy.clip_manager.feature.editor.engine

sealed class EditException(message: String?, cause: Throwable?) : Exception(message, cause)

class InvalidRangeException(message: String? = null) : EditException(message, null)

class InvalidEffectException(message: String? = null) : EditException(message, null)

class EmptyEditException(message: String? = null) : EditException(message, null)

class InputNotReadableException(message: String? = null, cause: Throwable? = null) :
    EditException(message, cause)

class UnsupportedStreamCopyException internal constructor(internal val block: CopyBlock) :
    EditException("streams cannot be copied: $block", null)

class EncodingFailedException(cause: Throwable) : EditException(cause.message, cause)
