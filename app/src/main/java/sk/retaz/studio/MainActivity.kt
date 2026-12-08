package sk.retaz.studio

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import sk.retaz.studio.ble.ConnState
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.data.Prefs
import sk.retaz.studio.player.Player
import sk.retaz.studio.player.PlayerService
import sk.retaz.studio.ui.MainScreen
import sk.retaz.studio.ui.RetazTheme

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        autoConnect()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { RetazTheme { MainScreen() } }
        val missing = requiredPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray()) else autoConnect()
    }

    private fun autoConnect() {
        if (!hasBluetoothPermission()) return
        val addr = Prefs.lastAddress.value ?: return
        if (Player.resume(this)) return
        if (Prefs.autoConnect.value && FairyManager.state.value == ConnState.DISCONNECTED && FairyManager.bluetoothOn) {
            FairyManager.connectAsync(addr, Prefs.lastName.value)
        }
        if (Prefs.autoConnect.value) PlayerService.start(this)
    }

    private fun hasBluetoothPermission(): Boolean {
        val p = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else Manifest.permission.ACCESS_FINE_LOCATION
        return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        fun requiredPermissions(): List<String> = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN); add(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
