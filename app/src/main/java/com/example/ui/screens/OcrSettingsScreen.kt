package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ocr.ExtractedShipment
import com.example.ocr.LogisticsDataExtractor
import com.example.ocr.OcrDetectedLine
import com.example.ocr.OcrFieldRole
import com.example.ocr.OcrTemplateConfig
import com.example.ocr.OcrTemplateRule
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LogisticsAmber
import com.example.ui.theme.StatusAlert
import com.example.ui.theme.StatusSuccess

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OcrSettingsScreen(
    currentConfig: OcrTemplateConfig,
    samplePhotoPath: String?,
    detectedLines: List<OcrDetectedLine>,
    isAnalyzingSample: Boolean,
    onCaptureSampleWithCamera: () -> Unit,
    onPickSampleFromGallery: (Uri) -> Unit,
    onUpdateLineRole: (Int, OcrFieldRole) -> Unit,
    onAutoSuggestRoles: () -> Unit,
    onSaveTemplateSettings: (OcrTemplateConfig) -> Unit,
    onResetDefaultSettings: () -> Unit,
    onBack: () -> Unit
) {
    var autoRotateSideways by remember(currentConfig) { mutableStateOf(currentConfig.autoRotateSideways) }
    var ignoreNoticeHeaders by remember(currentConfig) { mutableStateOf(currentConfig.ignoreNoticeHeaders) }
    var ignoreSenderFooter by remember(currentConfig) { mutableStateOf(currentConfig.ignoreSenderFooter) }
    var defaultCourier by remember(currentConfig) { mutableStateOf(currentConfig.defaultCourier) }

    var activeSelectedLineIndex by remember { mutableStateOf<Int?>(null) }
    var showRolePickerSheet by remember { mutableStateOf(false) }

    val sampleGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickSampleFromGallery(uri)
        }
    }

    // Live preview computed from current line assignments
    val previewConfig = remember(
        autoRotateSideways,
        ignoreNoticeHeaders,
        ignoreSenderFooter,
        defaultCourier,
        detectedLines
    ) {
        buildConfigFromLines(
            lines = detectedLines,
            samplePhotoPath = samplePhotoPath,
            autoRotateSideways = autoRotateSideways,
            ignoreNoticeHeaders = ignoreNoticeHeaders,
            ignoreSenderFooter = ignoreSenderFooter,
            defaultCourier = defaultCourier
        )
    }

    val livePreviewExtraction: ExtractedShipment? = remember(detectedLines, previewConfig) {
        if (detectedLines.isEmpty()) {
            null
        } else {
            LogisticsDataExtractor.extractFromAssignedLines(
                lines = detectedLines,
                fallbackSerialIndex = 1,
                templateConfig = previewConfig
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "OCR Envelope Settings & Trainer",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Capture sample envelope, select line areas & save",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            autoRotateSideways = true
                            ignoreNoticeHeaders = true
                            ignoreSenderFooter = true
                            defaultCourier = ""
                            onResetDefaultSettings()
                        },
                        modifier = Modifier.testTag("reset_ocr_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset defaults",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier.weight(0.4f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onSaveTemplateSettings(previewConfig)
                        },
                        modifier = Modifier
                            .weight(0.6f)
                            .testTag("save_ocr_settings_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save OCR Settings", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // STEP 1: Capture or Import Sample Envelope Photo
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(LogisticsAmber),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "1",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                        Column {
                            Text(
                                text = "Capture Sample Envelope Photo",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Take a photo or pick an envelope image to train line & area positions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onCaptureSampleWithCamera,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("capture_sample_envelope_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Capture Photo")
                        }

                        OutlinedButton(
                            onClick = {
                                sampleGalleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_sample_envelope_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("From Gallery")
                        }
                    }
                }
            }

            if (isAnalyzingSample) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Detecting orientation, text blocks & suggesting fields...",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // STEP 2: Interactive Area & Line Selector + Smart Suggestions
            if (detectedLines.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(ElectricCyan),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "2",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Select Area or Line to Map Fields",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Tap any highlighted box on photo or line below to change role",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            TextButton(
                                onClick = onAutoSuggestRoles,
                                modifier = Modifier.testTag("auto_suggest_roles_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = LogisticsAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Auto-Suggest",
                                    fontWeight = FontWeight.Bold,
                                    color = LogisticsAmber,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // Interactive Image with Clickable OCR Bounding Box Areas
                        if (!samplePhotoPath.isNullOrEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(230.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            ) {
                                AsyncImage(
                                    model = samplePhotoPath,
                                    contentDescription = "Sample envelope preview",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )

                                // Interactive Bounding Box Overlay
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(detectedLines) {
                                            detectTapGestures { tapOffset ->
                                                val normX = (tapOffset.x / size.width).coerceIn(0f, 1f)
                                                val normY = (tapOffset.y / size.height).coerceIn(0f, 1f)

                                                // Find tapped line box (or closest vertical box)
                                                val hit = detectedLines.firstOrNull { line ->
                                                    normX in (line.leftRatio - 0.04f)..(line.rightRatio + 0.04f) &&
                                                        normY in (line.topRatio - 0.02f)..(line.bottomRatio + 0.02f)
                                                } ?: detectedLines.minByOrNull { line ->
                                                    val cy = (line.topRatio + line.bottomRatio) / 2f
                                                    kotlin.math.abs(cy - normY)
                                                }

                                                if (hit != null) {
                                                    activeSelectedLineIndex = hit.index
                                                    showRolePickerSheet = true
                                                }
                                            }
                                        }
                                ) {
                                    detectedLines.forEach { line ->
                                        val roleColor = colorForRole(line.assignedRole)
                                        val isSelected = activeSelectedLineIndex == line.index
                                        val left = line.leftRatio * size.width
                                        val top = line.topRatio * size.height
                                        val boxW = ((line.rightRatio - line.leftRatio) * size.width).coerceAtLeast(24f)
                                        val boxH = ((line.bottomRatio - line.topRatio) * size.height).coerceAtLeast(14f)

                                        drawRoundRect(
                                            color = roleColor.copy(alpha = if (isSelected) 0.38f else 0.22f),
                                            topLeft = Offset(left, top),
                                            size = Size(boxW, boxH),
                                            cornerRadius = CornerRadius(6f, 6f)
                                        )
                                        drawRoundRect(
                                            color = roleColor,
                                            topLeft = Offset(left, top),
                                            size = Size(boxW, boxH),
                                            cornerRadius = CornerRadius(6f, 6f),
                                            style = Stroke(width = if (isSelected) 4f else 2.2f)
                                        )
                                    }
                                }
                            }
                        }

                        // Detected Lines List with Assigned Role Chips
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            detectedLines.forEach { line ->
                                val roleColor = colorForRole(line.assignedRole)
                                val isIgnored = line.assignedRole == OcrFieldRole.IGNORE

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(
                                            width = 1.dp,
                                            color = roleColor.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            activeSelectedLineIndex = line.index
                                            showRolePickerSheet = true
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag("ocr_template_line_${line.index}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    ) {
                                        Text(
                                            text = "Line #${line.index + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 10.sp
                                        )
                                        Text(
                                            text = line.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = if (line.assignedRole == OcrFieldRole.CONSIGNEE_NAME) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Medium
                                            },
                                            textDecoration = if (isIgnored) TextDecoration.LineThrough else TextDecoration.None,
                                            color = if (isIgnored) {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Role Badge Pill
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(roleColor.copy(alpha = 0.16f))
                                            .border(1.dp, roleColor.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isIgnored) Icons.Default.Block else Icons.Default.TouchApp,
                                            contentDescription = null,
                                            tint = roleColor,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = line.assignedRole.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = roleColor,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // STEP 3: Live Extraction Result Preview
            if (livePreviewExtraction != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = StatusSuccess.copy(alpha = 0.1f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Live Extraction Preview (From Selected Areas)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        PreviewFieldRow("Consignee Name", livePreviewExtraction.consigneeName.ifEmpty { "(Not detected - tap a line above)" })
                        PreviewFieldRow("AWB / Barcode", livePreviewExtraction.awbNumber.ifEmpty { "(None)" })
                        PreviewFieldRow("Courier Partner", livePreviewExtraction.courierPartner)
                        PreviewFieldRow("Phone Number", livePreviewExtraction.consigneePhone.ifEmpty { "(None)" })
                        PreviewFieldRow("Delivery Address", livePreviewExtraction.addressLine.ifEmpty { "(None)" })
                        PreviewFieldRow(
                            "City / State / PIN",
                            listOf(livePreviewExtraction.city, livePreviewExtraction.state, livePreviewExtraction.pincode)
                                .filter { it.isNotEmpty() }
                                .joinToString(" • ")
                                .ifEmpty { "(None)" }
                        )
                    }
                }
            }

            // STEP 4: Smart Envelope Parsing Preferences
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Automatic Envelope Filtering Rules",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    SettingSwitchRow(
                        title = "Auto-Detect & Rotate Sideways Envelopes",
                        subtitle = "Automatically rotates vertical/90°/270° envelope photos upright before extracting text",
                        checked = autoRotateSideways,
                        onCheckedChange = { autoRotateSideways = it },
                        testTag = "switch_auto_rotate"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    SettingSwitchRow(
                        title = "Ignore Document & Notice Headers",
                        subtitle = "Skips titles like 'Lok Adalat Notice December 2026' or 'BNPL NO' so they never overwrite Consignee Name",
                        checked = ignoreNoticeHeaders,
                        onCheckedChange = { ignoreNoticeHeaders = it },
                        testTag = "switch_ignore_headers"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    SettingSwitchRow(
                        title = "Ignore Sender Return Footer Line",
                        subtitle = "Ignores bottom sender return address & sender PIN (e.g. Deonar 400088) and extracts recipient only",
                        checked = ignoreSenderFooter,
                        onCheckedChange = { ignoreSenderFooter = it },
                        testTag = "switch_ignore_footer"
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Role Selection Bottom Sheet when user taps an area on the envelope photo or a line row
    if (showRolePickerSheet && activeSelectedLineIndex != null) {
        val targetLine = detectedLines.firstOrNull { it.index == activeSelectedLineIndex }
        if (targetLine != null) {
            ModalBottomSheet(
                onDismissRequest = { showRolePickerSheet = false },
                sheetState = rememberModalBottomSheetState()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Map Line #${targetLine.index + 1} To Field:",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = targetLine.text,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OcrFieldRole.entries.forEach { role ->
                        val isCurrent = targetLine.assignedRole == role
                        val roleColor = colorForRole(role)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isCurrent) roleColor.copy(alpha = 0.15f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    onUpdateLineRole(targetLine.index, role)
                                    showRolePickerSheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(roleColor)
                                )
                                Text(
                                    text = role.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                )
                            }

                            if (isCurrent) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = roleColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun PreviewFieldRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(120.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun colorForRole(role: OcrFieldRole): Color {
    return when (role) {
        OcrFieldRole.CONSIGNEE_NAME -> ElectricCyan
        OcrFieldRole.AWB_NUMBER -> LogisticsAmber
        OcrFieldRole.ADDRESS_LINE -> StatusSuccess
        OcrFieldRole.CITY_STATE_PIN -> Color(0xFF10B981)
        OcrFieldRole.PHONE -> Color(0xFFA855F7)
        OcrFieldRole.COURIER_PARTNER -> Color(0xFF3B82F6)
        OcrFieldRole.REFERENCE_NUMBER -> Color(0xFFF97316)
        OcrFieldRole.IGNORE -> StatusAlert
    }
}

private fun buildConfigFromLines(
    lines: List<OcrDetectedLine>,
    samplePhotoPath: String?,
    autoRotateSideways: Boolean,
    ignoreNoticeHeaders: Boolean,
    ignoreSenderFooter: Boolean,
    defaultCourier: String
): OcrTemplateConfig {
    val rules = lines.map { line ->
        OcrTemplateRule(
            lineIndex = line.index,
            sampleText = line.text,
            role = line.assignedRole,
            leftRatio = line.leftRatio,
            topRatio = line.topRatio,
            rightRatio = line.rightRatio,
            bottomRatio = line.bottomRatio
        )
    }
    val customIgnored = lines
        .filter { it.assignedRole == OcrFieldRole.IGNORE }
        .map { it.text.trim() }
        .filter { it.length >= 4 }
        .toSet()

    return OcrTemplateConfig(
        isTemplateActive = rules.isNotEmpty(),
        autoRotateSideways = autoRotateSideways,
        ignoreNoticeHeaders = ignoreNoticeHeaders,
        ignoreSenderFooter = ignoreSenderFooter,
        samplePhotoPath = samplePhotoPath,
        defaultCourier = defaultCourier,
        rules = rules,
        customIgnoredPhrases = customIgnored
    )
}
