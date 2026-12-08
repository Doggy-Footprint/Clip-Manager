package com.doggy.clip_manager.feature.browser

import com.doggy.clip_manager.core.model.FileOperationSource

val onlyLocalFiles = LocalFiles { source -> (source as FileOperationSource.Local).file }
