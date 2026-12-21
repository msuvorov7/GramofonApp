package com.example.gramofonapp.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import java.io.File

@Composable
fun AlbumArt(
    path: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    fallback: ImageVector = Icons.Default.MusicNote,
) {
    val file = path?.let(::File)
    if (file != null) {
        AsyncImage(
            model = file,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
            error = rememberVectorPainter(fallback),
        )
    } else {
        Box(modifier.background(Color.LightGray.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Icon(fallback, contentDescription = null, tint = Color.Gray)
        }
    }
}