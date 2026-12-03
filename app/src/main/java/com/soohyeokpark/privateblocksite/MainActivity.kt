package com.soohyeokpark.privateblocksite

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.soohyeokpark.privateblocksite.vpn.BlockVpnService

class MainActivity : ComponentActivity() {
    private var isVpnRunning = mutableStateOf(false)

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            startService(Intent(this, BlockVpnService::class.java).setAction(BlockVpnService.ACTION_START))
            isVpnRunning.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Scaffold { innerPadding ->
                    VpnControlScreen(
                        modifier = Modifier.padding(innerPadding),
                        isRunning = isVpnRunning.value,
                        onToggle = ::toggleVpn,
                    )
                }
            }
        }
    }

    private fun toggleVpn() {
        if (isVpnRunning.value) {
            startService(Intent(this, BlockVpnService::class.java).setAction(BlockVpnService.ACTION_STOP))
            isVpnRunning.value = false
            return
        }

        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            startService(Intent(this, BlockVpnService::class.java).setAction(BlockVpnService.ACTION_START))
            isVpnRunning.value = true
        }
    }
}

@Composable
fun VpnControlScreen(
    modifier: Modifier = Modifier,
    isRunning: Boolean,
    onToggle: () -> Unit,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = "private-block-site")
                Text(text = if (isRunning) "VPN 실행 중" else "VPN 꺼짐")
                Button(onClick = onToggle) {
                    Text(text = if (isRunning) "VPN 끄기" else "VPN 켜기")
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun VpnControlScreenPreview() {
    MaterialTheme {
        VpnControlScreen(isRunning = false, onToggle = {})
    }
}
