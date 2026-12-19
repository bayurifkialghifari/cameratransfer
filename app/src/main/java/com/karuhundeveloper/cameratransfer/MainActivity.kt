package com.karuhundeveloper.cameratransfer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.karuhundeveloper.cameratransfer.core.AppMode
import com.karuhundeveloper.cameratransfer.core.AppState
import com.karuhundeveloper.cameratransfer.core.FileGateway
import com.karuhundeveloper.cameratransfer.ui.AirGapRoot
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapStreamTheme

class MainActivity : ComponentActivity() {

    private var hasCameraPermission by mutableStateOf(false)
    private var selectedFile by mutableStateOf<FileGateway.ReadFile?>(null)
    private var pendingSaveBytes: ByteArray? = null
    private var pendingSaveName: String = "airgap_file.bin"

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    private val openFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        FileGateway.read(this, uri)
            .onSuccess { selectedFile = it }
            .onFailure { err ->
                Toast.makeText(
                    this,
                    getString(R.string.msg_file_error, err.message ?: "error"),
                    Toast.LENGTH_LONG,
                ).show()
            }
    }

    private val saveFileLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        val bytes = pendingSaveBytes ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult
        FileGateway.write(this, uri, bytes)
            .onSuccess {
                Toast.makeText(
                    this,
                    getString(R.string.msg_file_saved, pendingSaveName),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            .onFailure { err ->
                Toast.makeText(
                    this,
                    getString(R.string.msg_file_error, err.message ?: "error"),
                    Toast.LENGTH_LONG,
                ).show()
            }
        pendingSaveBytes = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshCameraPermission()

        setContent {
            AirGapStreamTheme {
                AirGapRoot(
                    hasCameraPermission = hasCameraPermission,
                    selectedFile = selectedFile,
                    onRequestCameraPermission = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onPickFile = {
                        openFileLauncher.launch(arrayOf("*/*"))
                    },
                    onSaveFile = { fileName, _, bytes ->
                        pendingSaveBytes = bytes
                        pendingSaveName = fileName
                        saveFileLauncher.launch(fileName)
                    },
                    onClearSelectedFile = { selectedFile = null },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshCameraPermission()
    }

    override fun onStop() {
        super.onStop()
        // Never keep the camera open when backgrounded.
        if (AppState.state.value.mode == AppMode.RECEIVING) {
            AppState.setMode(AppMode.IDLE)
        }
    }

    private fun refreshCameraPermission() {
        hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
    }
}
