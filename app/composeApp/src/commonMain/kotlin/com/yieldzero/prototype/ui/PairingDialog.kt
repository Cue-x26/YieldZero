package com.yieldzero.prototype.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.design.tokens.YieldZeroIconVectors
import com.yieldzero.prototype.sync.crypto.PairingPayload
import com.yieldzero.prototype.sync.crypto.SyncCrypto
import com.yieldzero.prototype.sync.pairing.PairingSessionManager
import com.yieldzero.prototype.sync.pairing.PairingSessionUiState
import com.yieldzero.prototype.sync.qr.PlatformCameraCapability
import com.yieldzero.prototype.sync.qr.PlatformQrScannerView
import com.yieldzero.prototype.sync.qr.QrCodeView
import kotlinx.coroutines.launch

enum class PairingTab {
    ENTER_CODE,
    SCAN_QR,
    SHOW_QR
}

@Composable
fun PairingDialog(
    sessionManager: PairingSessionManager,
    onDismiss: () -> Unit,
    onPairedSuccess: (peerName: String) -> Unit = {}
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes

    val uiState by sessionManager.uiState.collectAsState()
    val remainingSeconds by sessionManager.remainingSeconds.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(PairingTab.ENTER_CODE) }
    var rawInputCode by remember { mutableStateOf("") }
    var codeValidationError by remember { mutableStateOf<String?>(null) }

    // Start hosting QR code automatically if user switches to SHOW_QR;
    // When switching AWAY from SHOW_QR, cancel the hosted session immediately
    // unless currently waiting for approval or successfully paired.
    LaunchedEffect(activeTab) {
        if (activeTab == PairingTab.SHOW_QR) {
            sessionManager.startHostingPairing()
        } else {
            val current = sessionManager.uiState.value
            if (current !is PairingSessionUiState.AwaitingUserApproval && current !is PairingSessionUiState.PairedSuccess) {
                sessionManager.cancelSession()
            }
        }
    }

    // Trigger callback on PairedSuccess
    LaunchedEffect(uiState) {
        if (uiState is PairingSessionUiState.PairedSuccess) {
            val success = uiState as PairingSessionUiState.PairedSuccess
            onPairedSuccess(success.peerName)
        }
    }

    Dialog(
        onDismissRequest = {
            sessionManager.cancelSession()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.space4)
                .widthIn(max = 480.dp),
            shape = shapes.medium,
            color = colors.surface2,
            elevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.space4)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.space3)
            ) {
                // Title & Close Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pair Device",
                        color = colors.textPrimary,
                        style = typography.dialogTitle
                    )
                    IconButton(
                        onClick = {
                            sessionManager.cancelSession()
                            onDismiss()
                        },
                        modifier = Modifier.size(spacing.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = YieldZeroIconVectors.Close,
                            contentDescription = "Close",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(YieldZeroTheme.iconSizes.small)
                        )
                    }
                }

                // Check for User Approval Modal State first
                if (uiState is PairingSessionUiState.AwaitingUserApproval) {
                    val conf = (uiState as PairingSessionUiState.AwaitingUserApproval).confirmation
                    ApprovalCard(
                        peerName = conf.peerName,
                        fingerprint = conf.peerFingerprint,
                        sasCode = conf.sasVerificationCode,
                        onApprove = { sessionManager.approvePendingPairing() },
                        onDecline = { sessionManager.declinePendingPairing() }
                    )
                } else if (uiState is PairingSessionUiState.Lockout) {
                    LockoutCard(
                        onDismiss = {
                            sessionManager.cancelSession()
                            onDismiss()
                        }
                    )
                } else {
                    // Tab Selector: Enter Code | Scan QR | Show My QR
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.small)
                            .background(colors.surface3)
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TabPill(
                            title = "Enter Code",
                            selected = activeTab == PairingTab.ENTER_CODE,
                            onClick = { activeTab = PairingTab.ENTER_CODE }
                        )
                        TabPill(
                            title = "Scan QR",
                            selected = activeTab == PairingTab.SCAN_QR,
                            onClick = { activeTab = PairingTab.SCAN_QR }
                        )
                        TabPill(
                            title = "Show My QR",
                            selected = activeTab == PairingTab.SHOW_QR,
                            onClick = { activeTab = PairingTab.SHOW_QR }
                        )
                    }

                    // Active Tab Content
                    when (activeTab) {
                        PairingTab.ENTER_CODE -> {
                            EnterCodeSection(
                                code = rawInputCode,
                                onCodeChange = {
                                    rawInputCode = it
                                    codeValidationError = null
                                },
                                error = codeValidationError,
                                isConnecting = uiState is PairingSessionUiState.Connecting,
                                onConnect = {
                                    val cleaned = SyncCrypto.normalizePairingCode(rawInputCode)
                                    if (SyncCrypto.isValidPairingCode(rawInputCode)) {
                                        coroutineScope.launch {
                                            sessionManager.initiatePairingFromInput(rawInputCode)
                                        }
                                    } else {
                                        codeValidationError = "Invalid format. Expected 10-char code (e.g. YZ-A7K9-M2P4-X8)"
                                    }
                                },
                                onCancel = {
                                    sessionManager.cancelSession()
                                    onDismiss()
                                }
                            )
                        }
                        PairingTab.SCAN_QR -> {
                            ScanQrSection(
                                onScanned = { payloadStr ->
                                    coroutineScope.launch {
                                        sessionManager.initiatePairingFromInput(payloadStr)
                                    }
                                },
                                onError = { errMsg ->
                                    codeValidationError = errMsg
                                    activeTab = PairingTab.ENTER_CODE
                                },
                                onCancel = {
                                    activeTab = PairingTab.ENTER_CODE
                                }
                            )
                        }
                        PairingTab.SHOW_QR -> {
                            ShowQrSection(
                                sessionManager = sessionManager,
                                uiState = uiState,
                                remainingSeconds = remainingSeconds
                            )
                        }
                    }

                    // General status messages (Connecting, Error, PairedSuccess)
                    when (val state = uiState) {
                        is PairingSessionUiState.Connecting -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.space2)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                                Text(
                                    text = state.status,
                                    color = colors.textSecondary,
                                    style = typography.labelSmall
                                )
                            }
                        }
                        is PairingSessionUiState.Error -> {
                            Text(
                                text = state.message,
                                color = colors.danger,
                                style = typography.labelSmall,
                                textAlign = TextAlign.Center
                            )
                        }
                        is PairingSessionUiState.PairedSuccess -> {
                            Text(
                                text = "Successfully paired with ${state.peerName}!",
                                color = colors.success,
                                style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center
                            )
                        }
                        else -> {}
                    }
                }
            }
        }
    }
}

@Composable
private fun TabPill(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes

    Box(
        modifier = Modifier
            .clip(shapes.small)
            .background(if (selected) colors.surface1 else colors.surface3)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = if (selected) colors.accent else colors.textSecondary,
            style = typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        )
    }
}

@Composable
private fun EnterCodeSection(
    code: String,
    onCodeChange: (String) -> Unit,
    error: String?,
    isConnecting: Boolean,
    onConnect: () -> Unit,
    onCancel: () -> Unit
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.space2)
    ) {
        Text(
            text = "Enter the 10-character code displayed on your other device:",
            color = colors.textSecondary,
            style = typography.labelSmall
        )

        OutlinedTextField(
            value = code,
            onValueChange = onCodeChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text("e.g. YZ-A7K9-M2P4-X8", color = colors.textTertiary, style = typography.tabularMono)
            },
            textStyle = typography.tabularMono.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            ),
            singleLine = true,
            isError = error != null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onConnect() }),
            colors = TextFieldDefaults.outlinedTextFieldColors(
                textColor = colors.textPrimary,
                cursorColor = colors.accent,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.borderSubtle,
                errorBorderColor = colors.danger,
                backgroundColor = colors.surface1
            ),
            shape = shapes.small
        )

        if (error != null) {
            Text(
                text = error,
                color = colors.danger,
                style = typography.labelSmall
            )
        }

        Spacer(modifier = Modifier.height(spacing.space1))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minHeight = spacing.minTouchTarget)
            ) {
                Text("Cancel", color = colors.textSecondary, style = typography.buttonCompact)
            }

            Button(
                onClick = onConnect,
                enabled = !isConnecting && code.isNotBlank(),
                colors = ButtonDefaults.buttonColors(backgroundColor = colors.accent),
                shape = shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minHeight = spacing.minTouchTarget)
            ) {
                Text("Connect", color = colors.textInverse, style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun ScanQrSection(
    onScanned: (String) -> Unit,
    onError: (String) -> Unit,
    onCancel: () -> Unit
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes

    val cameraAvailable = remember { PlatformCameraCapability.isCameraAvailable() }

    if (!cameraAvailable) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.space3),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            Text(
                text = "No Camera Available",
                color = colors.warning,
                style = typography.dialogTitle
            )
            Text(
                text = "No working camera or video capture device was detected. Please use manual code pairing instead.",
                color = colors.textSecondary,
                style = typography.labelSmall,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onCancel,
                colors = ButtonDefaults.buttonColors(backgroundColor = colors.surface3),
                shape = shapes.small,
                modifier = Modifier.sizeIn(minHeight = spacing.minTouchTarget)
            ) {
                Text("Enter Pairing Code", color = colors.accent, style = typography.buttonCompact)
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(shapes.medium)
                .background(colors.surface1)
        ) {
            PlatformQrScannerView(
                onCodeScanned = onScanned,
                onError = onError,
                onCancel = onCancel,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ShowQrSection(
    sessionManager: PairingSessionManager,
    uiState: PairingSessionUiState,
    remainingSeconds: Int
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes

    // Recomposes cleanly whether retrieved from uiState or activePairingPayload
    val payload = (uiState as? PairingSessionUiState.GeneratingCode)?.pairingPayload
        ?: sessionManager.activePairingPayload

    if (payload != null) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            // Live Real QR Code View
            QrCodeView(
                payload = payload.toJson(),
                modifier = Modifier.size(200.dp)
            )

            // Manual Pairing Code
            Text(
                text = "PAIRING CODE",
                color = colors.textTertiary,
                style = typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = payload.pairingCode,
                color = colors.accent,
                style = typography.sectionHeading.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    fontFeatureSettings = "tnum"
                )
            )

            // Live Countdown Timer
            val minutes = remainingSeconds / 60
            val seconds = remainingSeconds % 60
            val timerText = String.format("%02d:%02d", minutes, seconds)

            Text(
                text = "Expires in $timerText",
                color = if (remainingSeconds < 30) colors.danger else colors.textSecondary,
                style = typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
            )
        }
    } else {
        CircularProgressIndicator(
            color = colors.accent,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun ApprovalCard(
    peerName: String,
    fingerprint: String,
    sasCode: String,
    onApprove: () -> Unit,
    onDecline: () -> Unit
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes

    val safeSas = sasCode.padEnd(6, '0')

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.small)
            .background(colors.surface1)
            .border(1.dp, colors.accent, shapes.small)
            .padding(spacing.space3),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.space2)
    ) {
        Text(
            text = "Verify Peer Device",
            color = colors.accent,
            style = typography.dialogTitle
        )
        Text(
            text = "Confirm the safety code matches on both screens before approving:",
            color = colors.textSecondary,
            style = typography.labelSmall,
            textAlign = TextAlign.Center
        )

        // 6-digit Visual SAS Code
        Text(
            text = "${safeSas.substring(0, 3)} ${safeSas.substring(3, 6)}",
            color = colors.textPrimary,
            style = typography.timerDial.copy(
                fontSize = 32.sp,
                letterSpacing = 4.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        )

        // Peer Details
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = peerName,
                color = colors.textPrimary,
                style = typography.bodyPrimary.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = fingerprint,
                color = colors.textTertiary,
                style = typography.tabularMono.copy(fontSize = 11.sp)
            )
        }

        Spacer(modifier = Modifier.height(spacing.space2))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            TextButton(
                onClick = onDecline,
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minHeight = spacing.minTouchTarget)
            ) {
                Text("Decline", color = colors.danger, style = typography.buttonCompact)
            }
            Button(
                onClick = onApprove,
                colors = ButtonDefaults.buttonColors(backgroundColor = colors.accent),
                shape = shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minHeight = spacing.minTouchTarget)
            ) {
                Text("Approve & Pair", color = colors.textInverse, style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun LockoutCard(onDismiss: () -> Unit) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.small)
            .background(colors.surface1)
            .border(1.dp, colors.danger, shapes.small)
            .padding(spacing.space3),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.space2)
    ) {
        Text(
            text = "Pairing Locked",
            color = colors.danger,
            style = typography.dialogTitle
        )
        Text(
            text = "Too many failed pairing attempts. For security reasons, pairing has been temporarily disabled.",
            color = colors.textSecondary,
            style = typography.labelSmall,
            textAlign = TextAlign.Center
        )
        Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(backgroundColor = colors.surface3),
            shape = shapes.small,
            modifier = Modifier.sizeIn(minHeight = spacing.minTouchTarget)
        ) {
            Text("Close", color = colors.textPrimary, style = typography.buttonCompact)
        }
    }
}
