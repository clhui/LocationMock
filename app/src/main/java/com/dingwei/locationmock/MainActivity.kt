package com.dingwei.locationmock

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.dingwei.locationmock.ui.screen.MainScreen
import com.dingwei.locationmock.ui.theme.LocationMockTheme
import org.osmdroid.config.Configuration

class MainActivity : ComponentActivity() {

    private var mockService: MockLocationService? = null
    private var isServiceBound by mutableStateOf(false)
    private var isMockActive by mutableStateOf(false)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as MockLocationService.LocalBinder
            mockService = binder.getService()
            isServiceBound = true
            isMockActive = mockService?.isRunning() ?: false
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            mockService = null
            isServiceBound = false
            isMockActive = false
        }
    }

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val allGranted = permissions.values.all { it }
            if (allGranted) {
                startMockLocationService()
            } else {
                Toast.makeText(this, "需要存储权限来缓存地图数据", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 配置 osmdroid
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = filesDir
            osmdroidTileCache = cacheDir
        }

        setContent {
            LocationMockTheme {
                MainScreen(
                    isMockActive = isMockActive,
                    isServiceBound = isServiceBound,
                    currentLocation = mockService?.getCurrentLocation(),
                    onStartMock = { lat, lng -> startMocking(lat, lng) },
                    onStopMock = { stopMocking() },
                    onUpdateLocation = { lat, lng -> updateMockLocation(lat, lng) }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        bindMockService()
    }

    override fun onStop() {
        super.onStop()
        if (isServiceBound) {
            unbindService(serviceConnection)
            isServiceBound = false
        }
    }

    private fun bindMockService() {
        val intent = Intent(this, MockLocationService::class.java)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    private fun startMocking(latitude: Double, longitude: Double) {
        if (!checkMockLocationEnabled()) {
            Toast.makeText(
                this,
                "请先在 开发者选项 → 选择模拟位置信息应用 中选择本应用",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        checkStoragePermission()

        val intent = Intent(this, MockLocationService::class.java).apply {
            putExtra("latitude", latitude)
            putExtra("longitude", longitude)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopMocking() {
        val intent = Intent(this, MockLocationService::class.java)
        stopService(intent)
        isMockActive = false
    }

    private fun updateMockLocation(latitude: Double, longitude: Double) {
        mockService?.updateLocation(latitude, longitude)
    }

    private fun startMockLocationService() {
        // Service will be started via startMocking
    }

    private fun checkMockLocationEnabled(): Boolean {
        return try {
            val mockLocationApps = Settings.Secure.getString(
                contentResolver,
                Settings.Secure.MOCK_LOCATION
            )
            mockLocationApps?.contains(packageName) == true
        } catch (e: Exception) {
            false
        }
    }

    private fun checkStoragePermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        }
    }
}
