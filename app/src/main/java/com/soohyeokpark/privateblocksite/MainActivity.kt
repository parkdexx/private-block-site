package com.soohyeokpark.privateblocksite

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.soohyeokpark.privateblocksite.blocklist.BlockListStore
import com.soohyeokpark.privateblocksite.vpn.BlockVpnService
import com.soohyeokpark.privateblocksite.vpn.VpnStateStore

class MainActivity : ComponentActivity() {
    private var isVpnRunning = mutableStateOf(false)
    private var isIgnoringBatteryOptimizations = mutableStateOf(false)
    private lateinit var blockListStore: BlockListStore
    private lateinit var vpnStateStore: VpnStateStore

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK) startVpn()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {}

    private val batteryOptimizationLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { refreshBatteryOptimizationState() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        blockListStore = BlockListStore(this)
        vpnStateStore = VpnStateStore(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Scaffold { innerPadding ->
                    HomeScreen(
                        modifier = Modifier.padding(innerPadding),
                        isVpnRunning = isVpnRunning.value,
                        onToggleVpn = ::toggleVpn,
                        isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations.value,
                        onRequestIgnoreBatteryOptimizations = ::requestIgnoreBatteryOptimizations,
                        store = blockListStore,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isVpnRunning.value = vpnStateStore.isEnabled
        refreshBatteryOptimizationState()
    }

    private fun refreshBatteryOptimizationState() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        isIgnoringBatteryOptimizations.value = powerManager.isIgnoringBatteryOptimizations(packageName)
    }

    private fun requestIgnoreBatteryOptimizations() {
        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName"),
        )
        try {
            batteryOptimizationLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            // Some device images don't ship this settings screen; nothing to fall back to here.
        }
    }

    private fun toggleVpn() {
        if (isVpnRunning.value) {
            vpnStateStore.isEnabled = false
            startService(Intent(this, BlockVpnService::class.java).setAction(BlockVpnService.ACTION_STOP))
            isVpnRunning.value = false
            return
        }

        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            startVpn()
        }
    }

    private fun startVpn() {
        vpnStateStore.isEnabled = true
        startService(Intent(this, BlockVpnService::class.java).setAction(BlockVpnService.ACTION_START))
        isVpnRunning.value = true
    }
}

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    isVpnRunning: Boolean,
    onToggleVpn: () -> Unit,
    isIgnoringBatteryOptimizations: Boolean,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    store: BlockListStore,
) {
    val domains = remember { mutableStateListOf<String>().apply { addAll(store.getDomains()) } }
    var newDomain by remember { mutableStateOf("") }

    Surface(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text(text = "private-block-site")
            Text(text = if (isVpnRunning) "VPN 실행 중" else "VPN 꺼짐")
            Button(onClick = onToggleVpn) {
                Text(text = if (isVpnRunning) "VPN 끄기" else "VPN 켜기")
            }

            if (!isIgnoringBatteryOptimizations) {
                Text(
                    text = "배터리 최적화 제외가 필요합니다 (화면이 꺼져도 차단이 계속 동작하려면 필요)",
                    modifier = Modifier.padding(top = 8.dp),
                )
                Button(onClick = onRequestIgnoreBatteryOptimizations) {
                    Text("배터리 최적화 제외 요청")
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            Text(text = "차단 목록")
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newDomain,
                    onValueChange = { newDomain = it },
                    label = { Text("도메인 추가") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = {
                    domains.clear()
                    domains.addAll(store.addDomain(newDomain))
                    newDomain = ""
                }) {
                    Text("추가")
                }
            }

            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(domains) { domain ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = domain)
                        TextButton(onClick = {
                            domains.clear()
                            domains.addAll(store.removeDomain(domain))
                        }) {
                            Text("삭제")
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun HomeScreenPreview() {
    MaterialTheme {
        Surface {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "private-block-site")
                Text(text = "VPN 꺼짐")
            }
        }
    }
}
