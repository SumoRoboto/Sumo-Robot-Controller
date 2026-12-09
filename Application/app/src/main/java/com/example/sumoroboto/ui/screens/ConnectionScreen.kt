package com.example.sumoroboto.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.sumoroboto.data.bluetooth.BluetoothConnectionState
import com.example.sumoroboto.data.bluetooth.BluetoothDeviceModel
import com.example.sumoroboto.ui.components.BluetoothRadarView
import com.example.sumoroboto.ui.components.ExclamationTriangleIllustration
import com.example.sumoroboto.ui.components.FloatingSumoLogoHero
import kotlinx.coroutines.delay

private enum class PairingStep(val order: Int) {
    WELCOME(0),
    PREPARE(1),
    SCANNING(2),
    NOT_FOUND(3)
}

@Composable
fun ConnectionScreen(
    connectionState: BluetoothConnectionState,
    bondedDevices: List<BluetoothDeviceModel>,
    discoveredDevices: List<BluetoothDeviceModel>,
    isScanning: Boolean,
    onConnectDevice: (BluetoothDeviceModel) -> Unit,
    onStartScan: () -> Unit,
    onRefresh: () -> Unit,
    onStopScan: () -> Unit = {},
    onConnectVirtual: () -> Unit = {
        val virtual = bondedDevices.firstOrNull { it.isVirtual }
        if (virtual != null) onConnectDevice(virtual)
    },
    onClearError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var currentStep by remember { mutableStateOf(PairingStep.WELCOME) }
    var scanAttemptKey by remember { mutableIntStateOf(0) }
    var pendingScanAfterPermission by remember { mutableStateOf(false) }

    var hasPermissions by remember {
        mutableStateOf(checkBluetoothPermissions(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasPermissions = results.values.all { it }
        if (hasPermissions) {
            onRefresh()
            if (pendingScanAfterPermission) {
                pendingScanAfterPermission = false
                onClearError()
                onStartScan()
                scanAttemptKey++
                currentStep = PairingStep.SCANNING
            }
        } else {
            pendingScanAfterPermission = false
        }
    }

    // Physical Bluetooth devices only (Virtual Sumo Robot is offered via dedicated shortcut)
    val physicalDevices = remember(bondedDevices, discoveredDevices) {
        val seen = mutableSetOf<String>()
        val combined = mutableListOf<BluetoothDeviceModel>()

        discoveredDevices.filter { !it.isVirtual }.forEach {
            if (seen.add(it.address)) combined.add(it)
        }
        bondedDevices.filter { !it.isVirtual }.forEach {
            if (seen.add(it.address)) combined.add(it)
        }
        combined
    }

    // Transition immediately to the warning screen when a Bluetooth connection error occurs
    LaunchedEffect(connectionState) {
        if (connectionState is BluetoothConnectionState.Error && currentStep == PairingStep.SCANNING) {
            onStopScan()
            currentStep = PairingStep.NOT_FOUND
        }
    }

    // Radar timing & automatic "Couldn't find any device" fallback
    LaunchedEffect(currentStep, scanAttemptKey) {
        if (currentStep == PairingStep.SCANNING) {
            val startTime = System.currentTimeMillis()
            val minRadarDurationMs = 2600L
            val maxEmptyScanWaitMs = 7000L

            while (currentStep == PairingStep.SCANNING) {
                delay(250L)
                val elapsed = System.currentTimeMillis() - startTime
                val isConnecting = connectionState is BluetoothConnectionState.Connecting

                if (!isConnecting && physicalDevices.isEmpty() && elapsed >= minRadarDurationMs) {
                    if (!isScanning || elapsed >= maxEmptyScanWaitMs) {
                        onStopScan()
                        currentStep = PairingStep.NOT_FOUND
                        break
                    }
                }
            }
        }
    }

    // Handle system Back button cleanly across the 4 steps
    BackHandler(enabled = currentStep != PairingStep.WELCOME) {
        when (currentStep) {
            PairingStep.PREPARE -> currentStep = PairingStep.WELCOME
            PairingStep.SCANNING -> {
                onStopScan()
                onClearError()
                currentStep = PairingStep.PREPARE
            }
            PairingStep.NOT_FOUND -> {
                onClearError()
                currentStep = PairingStep.PREPARE
            }
            PairingStep.WELCOME -> Unit
        }
    }

    fun startScanningFlow() {
        hasPermissions = checkBluetoothPermissions(context)
        if (!hasPermissions) {
            pendingScanAfterPermission = true
            permissionLauncher.launch(getRequiredPermissions())
            return
        }
        onClearError()
        onRefresh()
        onStartScan()
        scanAttemptKey++
        currentStep = PairingStep.SCANNING
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        AnimatedContent(
            targetState = currentStep,
            transitionSpec = {
                val forward = targetState.order >= initialState.order
                val duration = 300
                if (forward) {
                    (slideInHorizontally(tween(duration)) { it / 4 } + fadeIn(tween(duration)))
                        .togetherWith(slideOutHorizontally(tween(duration)) { -it / 4 } + fadeOut(tween(duration)))
                } else {
                    (slideInHorizontally(tween(duration)) { -it / 4 } + fadeIn(tween(duration)))
                        .togetherWith(slideOutHorizontally(tween(duration)) { it / 4 } + fadeOut(tween(duration)))
                }
            },
            label = "PairingStepTransition"
        ) { step ->
            when (step) {
                PairingStep.WELCOME -> {
                    WelcomePairingStep(
                        onStartPairing = {
                            hasPermissions = checkBluetoothPermissions(context)
                            currentStep = PairingStep.PREPARE
                        },
                        onConnectVirtual = onConnectVirtual
                    )
                }

                PairingStep.PREPARE -> {
                    PreparePairingStep(
                        hasPermissions = hasPermissions,
                        onBack = { currentStep = PairingStep.WELCOME },
                        onRequestPermission = {
                            permissionLauncher.launch(getRequiredPermissions())
                        },
                        onContinue = { startScanningFlow() }
                    )
                }

                PairingStep.SCANNING -> {
                    ScanningPairingStep(
                        devices = physicalDevices,
                        isScanning = isScanning,
                        connectionState = connectionState,
                        onBack = {
                            onStopScan()
                            onClearError()
                            currentStep = PairingStep.PREPARE
                        },
                        onRescan = { startScanningFlow() },
                        onSelectDevice = { onConnectDevice(it) },
                        onConnectVirtual = {
                            onStopScan()
                            onConnectVirtual()
                        }
                    )
                }

                PairingStep.NOT_FOUND -> {
                    ErrorNotFoundStep(
                        connectionState = connectionState,
                        onBack = {
                            onClearError()
                            currentStep = PairingStep.PREPARE
                        },
                        onTryAgain = { startScanningFlow() },
                        onConnectVirtual = {
                            onClearError()
                            onConnectVirtual()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomePairingStep(
    onStartPairing: () -> Unit,
    onConnectVirtual: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.background

    Box(modifier = Modifier.fillMaxSize()) {
        // Soft atmospheric gradient backdrop at the top behind the logo
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.16f),
                            primaryColor.copy(alpha = 0.05f),
                            bgColor
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(0.55f))

            FloatingSumoLogoHero(
                logoSize = 156.dp,
                showPulseHalo = false
            )

            Spacer(modifier = Modifier.weight(0.45f))

            Text(
                text = "Let's connect with\nthe Sumo Robot!",
                fontSize = 28.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.3).sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Pair your Mini Sumo Robot via Bluetooth to stream real-time telemetry and run matches.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.weight(0.65f))

            Button(
                onClick = onStartPairing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryColor,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = "Start Pairing",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            TextButton(onClick = onConnectVirtual) {
                Icon(
                    imageVector = Icons.Default.SmartToy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Use Virtual Sumo Robot (Demo)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PreparePairingStep(
    hasPermissions: Boolean,
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.padding(top = 4.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Make sure your\nrobot is on",
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.3).sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Power on the Sumo Robot and verify that its Bluetooth module is blinking and ready to pair.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!hasPermissions) {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFFFF9800).copy(alpha = 0.5f)),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFFF9800).copy(alpha = 0.12f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color(0xFFFF9800),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Bluetooth permission is required to search.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onRequestPermission,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFF9800),
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Allow", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            FloatingSumoLogoHero(
                logoSize = 152.dp,
                showPulseHalo = true
            )
        }

        Button(
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .height(56.dp),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Text(
                text = "Continue",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ScanningPairingStep(
    devices: List<BluetoothDeviceModel>,
    isScanning: Boolean,
    connectionState: BluetoothConnectionState,
    onBack: () -> Unit,
    onRescan: () -> Unit,
    onSelectDevice: (BluetoothDeviceModel) -> Unit,
    onConnectVirtual: () -> Unit
) {
    val isConnecting = connectionState is BluetoothConnectionState.Connecting

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }

            if (!isScanning && !isConnecting) {
                IconButton(onClick = onRescan) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Scan again",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val headline = when {
            connectionState is BluetoothConnectionState.Connecting ->
                "Connecting to\n${connectionState.deviceName}..."
            isScanning && devices.isEmpty() ->
                "Looking for\nnearby devices"
            devices.isNotEmpty() ->
                "Nearby devices\nfound"
            else ->
                "Looking for\nnearby devices"
        }

        Text(
            text = headline,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.3).sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = when {
                isConnecting -> "Opening Bluetooth serial link (SPP)..."
                devices.isNotEmpty() -> "Tap your Sumo Robot on the radar or list below to connect."
                else -> "Scanning Bluetooth Classic modules within range..."
            },
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (devices.isEmpty()) 1f else 0.56f),
            contentAlignment = Alignment.Center
        ) {
            BluetoothRadarView(
                devices = devices,
                isScanning = isScanning,
                isConnecting = isConnecting,
                onDeviceClick = { device ->
                    if (!isConnecting) onSelectDevice(device)
                }
            )
        }

        AnimatedVisibility(
            visible = devices.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.44f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(devices, key = { it.address }) { device ->
                    val isConnectingThis =
                        connectionState is BluetoothConnectionState.Connecting &&
                            connectionState.deviceName == device.name
                    DevicePillRow(
                        device = device,
                        isConnecting = isConnectingThis,
                        enabled = !isConnecting,
                        onConnect = { onSelectDevice(device) }
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            TextButton(onClick = onConnectVirtual, enabled = !isConnecting) {
                Text(
                    text = "Switch to Virtual Sumo Robot",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ErrorNotFoundStep(
    connectionState: BluetoothConnectionState,
    onBack: () -> Unit,
    onTryAgain: () -> Unit,
    onConnectVirtual: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorMsg = (connectionState as? BluetoothConnectionState.Error)?.message

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.padding(top = 4.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = if (errorMsg != null) {
                "Couldn't connect to\nthe robot, try again?"
            } else {
                "Couldn't find any\ndevice, try again?"
            },
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.3).sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = errorMsg
                ?: "Make sure Bluetooth is enabled on your phone and the Sumo Robot is powered on nearby.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            ExclamationTriangleIllustration()
        }

        Button(
            onClick = onTryAgain,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = primaryColor.copy(alpha = 0.16f),
                contentColor = primaryColor
            ),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp
            )
        ) {
            Text(
                text = "Try Again",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            TextButton(onClick = onConnectVirtual) {
                Icon(
                    imageVector = Icons.Default.SmartToy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Continue with Virtual Sumo Robot",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DevicePillRow(
    device: BluetoothDeviceModel,
    isConnecting: Boolean,
    enabled: Boolean,
    onConnect: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled) { onConnect() },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Bluetooth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = device.name,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (device.isBonded) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "PAIRED",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = device.address,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isConnecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = "Connect",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun checkBluetoothPermissions(context: Context): Boolean {
    val permissions = getRequiredPermissions()
    return permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
}

private fun getRequiredPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN
        )
    } else {
        arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN
        )
    }
}
