package com.doggy.clip_manager.feature.sidelayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.ImageRepository
import com.doggy.clip_manager.core.extension.ImagePicker
import com.doggy.clip_manager.core.model.ImageAsset
import com.doggy.clip_manager.core.ui.rememberStoragePermissionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ImageGridViewModel @Inject constructor(
    private val imageRepository: ImageRepository,
) : ViewModel() {
    private val mutableImages = MutableStateFlow<List<ImageAsset>>(emptyList())
    val images: StateFlow<List<ImageAsset>> = mutableImages.asStateFlow()

    fun reload() {
        viewModelScope.launch {
            mutableImages.value = runCatching { imageRepository.listImages() }.getOrDefault(emptyList())
        }
    }
}

internal class ImageGridPicker @Inject constructor() : ImagePicker {
    @Composable
    override fun Content(onImageSelected: (ImageAsset) -> Unit, modifier: Modifier) = ImageGridRoute(onImageSelected, modifier)
}

/** The device's images; picking one hands it back, for example to add an image overlay in the editor. */
@Composable
fun ImageGridRoute(
    onImageSelected: (ImageAsset) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ImageGridViewModel = hiltViewModel(),
) {
    val permission = rememberStoragePermissionState()
    val images by viewModel.images.collectAsStateWithLifecycle()
    LaunchedEffect(permission.granted) {
        if (permission.granted) viewModel.reload()
    }
    ImageGridScreen(images = images, onImageSelected = onImageSelected, modifier = modifier)
}
