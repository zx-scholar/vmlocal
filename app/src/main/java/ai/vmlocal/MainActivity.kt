package ai.vmlocal

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MainScreen() }
    }
}

@Composable
private fun MainScreen() {
    val context = LocalContext.current
    val status = MockLocationService.status.value
    val message = MockLocationService.message.value
    var latInput by remember { mutableStateOf("39.9042") }
    var lngInput by remember { mutableStateOf("116.4074") }

    val permissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            startMocking(context, latInput, lngInput)
        }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = when (status) {
                        MockLocationService.Status.RUNNING -> "运行中"
                        MockLocationService.Status.ERROR -> "出错"
                        MockLocationService.Status.IDLE -> "未启动"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = latInput,
                    onValueChange = { latInput = it },
                    label = { Text("纬度") }
                )
                OutlinedTextField(
                    value = lngInput,
                    onValueChange = { lngInput = it },
                    label = { Text("经度") }
                )
                Button(
                    onClick = { launcher.launch(permissions) },
                    enabled = status != MockLocationService.Status.RUNNING
                ) {
                    Text("开始模拟")
                }
                Button(
                    onClick = {
                        context.stopService(Intent(context, MockLocationService::class.java))
                    },
                    enabled = status == MockLocationService.Status.RUNNING
                ) {
                    Text("停止")
                }
                if (message.isNotEmpty()) {
                    Text(message)
                }
                Text("使用前请在「开发者选项 → 选择模拟位置信息应用」中选中本应用。")
            }
        }
    }
}

private fun startMocking(context: Context, lat: String, lng: String) {
    val intent = Intent(context, MockLocationService::class.java).apply {
        putExtra(MockLocationService.EXTRA_LAT, lat.toDoubleOrNull() ?: return)
        putExtra(MockLocationService.EXTRA_LNG, lng.toDoubleOrNull() ?: return)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
}
