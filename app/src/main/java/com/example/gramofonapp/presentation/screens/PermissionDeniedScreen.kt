package com.example.gramofonapp.presentation.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat

@Composable
fun PermissionDeniedScreen(
    audioPermission: String,
    onLaunchPermissionRequest: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Нам нужен доступ к файлам, чтобы найти музыку",
            modifier = Modifier.padding(16.dp)
        )
        Button(onClick = {
            // Проверяем, заблокировала ли система показ окна
            val activity = context as? Activity
            val shouldShowRationale = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, audioPermission)
            } ?: false

            if (!shouldShowRationale) {
                // Если окно заблокировано — отправляем в системные настройки
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            } else {
                // Если окно еще можно показать — дергаем коллбек
                onLaunchPermissionRequest()
            }
        }) {
            Text("Дать разрешение")
        }
    }
}