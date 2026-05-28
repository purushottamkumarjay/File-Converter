package com.example.ui

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.ConversionHistory
import com.example.ui.theme.*
import com.example.util.ShareUtils
import com.example.viewmodel.ConversionItem
import com.example.viewmodel.ConverterViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterDashboard(
    viewModel: ConverterViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    val queueItems by viewModel.conversionQueue.collectAsStateWithLifecycle()
    val historyItems by viewModel.conversionHistory.collectAsStateWithLifecycle()
    val bulkTarget by viewModel.bulkTargetFormat.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessingActive.collectAsStateWithLifecycle()

    // Activity launcher for choosing multiple files to convert
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                viewModel.addFilesToQueue(context, uris)
            }
        }
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Transform,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "File Converter",
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 22.sp,
                            color = TextLight,
                            letterSpacing = 0.5.sp
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = SlateDarkBg
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = SlateElevated,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 0) Icons.Filled.Transform else Icons.Outlined.Transform,
                            contentDescription = "Convert Files"
                        )
                    },
                    label = { Text("Converter") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = EmeraldPrimary,
                        selectedTextColor = EmeraldPrimary,
                        indicatorColor = SlateBorder,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == 1) Icons.Filled.History else Icons.Outlined.History,
                            contentDescription = "History Log"
                        )
                    },
                    label = { Text("History") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = EmeraldPrimary,
                        selectedTextColor = EmeraldPrimary,
                        indicatorColor = SlateBorder,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted
                    )
                )
            }
        },
        containerColor = SlateDarkBg,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            when (selectedTab) {
                0 -> ConvertScreen(
                    queueItems = queueItems,
                    bulkTarget = bulkTarget,
                    isProcessing = isProcessing,
                    onPickFiles = {
                        filePickerLauncher.launch(
                            arrayOf("image/png", "image/jpeg", "image/webp", "application/pdf")
                        )
                    },
                    onSetBulkTarget = { viewModel.setBulkTargetFormat(it) },
                    onUpdateItemTarget = { id, target -> viewModel.updateItemTargetFormat(id, target) },
                    onRemoveItem = { viewModel.removeItem(it) },
                    onClearAll = { viewModel.clearQueue() },
                    onConvert = { viewModel.processQueue(context) }
                )
                1 -> HistoryScreen(
                    historyItems = historyItems,
                    onShareFile = { file -> ShareUtils.shareFile(context, file) },
                    onDeleteHistory = { viewModel.deleteHistoryItem(it) },
                    onClearHistory = { viewModel.clearAllHistory(historyItems) }
                )
            }
        }
    }
}

@Composable
fun ConvertScreen(
    queueItems: List<ConversionItem>,
    bulkTarget: String,
    isProcessing: Boolean,
    onPickFiles: () -> Unit,
    onSetBulkTarget: (String) -> Unit,
    onUpdateItemTarget: (String, String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearAll: () -> Unit,
    onConvert: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Upper Controls: Drop Zone & Target Selection Panel
        AnimatedContent(
            targetState = queueItems.isEmpty(),
            transitionSpec = {
                fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(220))
            },
            label = "ScreenState"
        ) { isEmpty ->
            if (isEmpty) {
                EmptyStateUploadArea(onPickFiles)
            } else {
                ActiveQueueHeaderControls(
                    queueSize = queueItems.size,
                    bulkTarget = bulkTarget,
                    isProcessing = isProcessing,
                    onPickMore = onPickFiles,
                    onSetBulkTarget = onSetBulkTarget,
                    onClearAll = onClearAll
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Core conversion queue section
        Box(modifier = Modifier.weight(1f)) {
            if (queueItems.isNotEmpty()) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(queueItems, key = { it.id }) { item ->
                        QueueItemCard(
                            item = item,
                            isProcessing = isProcessing,
                            onUpdateTarget = { onUpdateItemTarget(item.id, it) },
                            onRemove = { onRemoveItem(item.id) }
                        )
                    }
                }
            } else {
                // Formatting guide block
                FormatInstructionsPanel()
            }
        }

        // Action drawer or master action button
        if (queueItems.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            val pendingCount = queueItems.count { it.status == ConversionItem.Status.QUEUED }
            Button(
                onClick = onConvert,
                enabled = !isProcessing && pendingCount > 0,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = SlateDarkBg,
                    disabledContainerColor = SlateBorder,
                    disabledContentColor = TextMuted
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("convert_action_button"),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 4.dp,
                    pressedElevation = 8.dp
                )
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        color = SlateDarkBg,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Converting files...", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                } else {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (pendingCount > 0) "Convert $pendingCount Pending Files" else "All Files Processed",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateUploadArea(onPickFiles: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SlateElevated)
            .clickable { onPickFiles() }
            .drawBehind {
                val stroke = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(15f, 15f), 0f)
                )
                drawRoundRect(
                    color = EmeraldGlow.copy(alpha = 0.4f),
                    style = stroke,
                    cornerRadius = CornerRadius(16.dp.toPx())
                )
            }
            .testTag("drop_zone_upload_area"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(EmeraldPrimary.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudUpload,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Select Files to Convert",
                fontWeight = FontWeight.Bold,
                color = TextLight,
                fontSize = 18.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Accepts PNG, JPG, WEBP and PDF documents",
                color = TextMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun ActiveQueueHeaderControls(
    queueSize: Int,
    bulkTarget: String,
    isProcessing: Boolean,
    onPickMore: () -> Unit,
    onSetBulkTarget: (String) -> Unit,
    onClearAll: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SlateElevated),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Batch Queue ($queueSize Files)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextLight
                )
                
                Row {
                    IconButton(
                        onClick = onPickMore,
                        enabled = !isProcessing,
                        modifier = Modifier.testTag("add_files_button")
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "Add More", tint = EmeraldPrimary)
                    }
                    IconButton(
                        onClick = onClearAll,
                        enabled = !isProcessing,
                        modifier = Modifier.testTag("clear_queue_button")
                    ) {
                        Icon(imageVector = Icons.Default.DeleteSweep, contentDescription = "Clear Queue", tint = ErrorRed)
                    }
                }
            }

            Divider(color = SlateBorder, modifier = Modifier.padding(vertical = 12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Batch Target", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TextMuted)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Apply to queued images", fontSize = 11.sp, color = TextMuted.copy(alpha = 0.7f))
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SlateDarkBg)
                        .padding(2.dp)
                ) {
                    val formats = listOf("PDF", "PNG", "JPG")
                    formats.forEach { format ->
                        val isSelected = bulkTarget == format
                        Text(
                            text = format,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (isSelected) SlateDarkBg else TextMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) EmeraldPrimary else Color.Transparent)
                                .clickable { if (!isProcessing) onSetBulkTarget(format) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QueueItemCard(
    item: ConversionItem,
    isProcessing: Boolean,
    onUpdateTarget: (String) -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val isItemProcessing = item.status == ConversionItem.Status.PROCESSING

    ElevatedCard(
        colors = CardDefaults.cardColors(containerColor = SlateElevated),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // File Preview Thumbnail or Generic Badge
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SlateDarkBg),
                    contentAlignment = Alignment.Center
                ) {
                    val ext = item.fileDetails.extension
                    if (ext in listOf("png", "jpg", "jpeg", "webp")) {
                        AsyncImage(
                            model = item.fileDetails.uri,
                            contentDescription = "thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // PDF badge
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = "pdf",
                            tint = ErrorRed,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileDetails.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${Formatter.formatShortFileSize(context, item.fileDetails.size)} • ${item.fileDetails.extension.uppercase()}",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Delete action or status checkmark
                when (item.status) {
                    ConversionItem.Status.QUEUED -> {
                        IconButton(
                            onClick = onRemove,
                            enabled = !isProcessing,
                            modifier = Modifier.testTag("remove_item_${item.id}")
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Remove", tint = TextMuted)
                        }
                    }
                    ConversionItem.Status.PROCESSING -> {
                        CircularProgressIndicator(
                            color = EmeraldPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    ConversionItem.Status.COMPLETED -> {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Done",
                            tint = SuccessGreen,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    ConversionItem.Status.FAILED -> {
                        Icon(
                            imageVector = Icons.Default.Error,
                            contentDescription = "Error",
                            tint = ErrorRed,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            // Expanding operational row for settings and actions
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Inline format selector for queued items
                if (item.status == ConversionItem.Status.QUEUED) {
                    val isPdf = item.fileDetails.extension == "pdf"
                    val legalFormats = if (isPdf) listOf("PNG", "JPG") else listOf("PDF", "PNG", "JPG")

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Convert to:", fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(SlateDarkBg)
                                .padding(1.dp)
                        ) {
                            legalFormats.forEach { f ->
                                val selected = item.targetFormat == f
                                Text(
                                    text = f,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) SlateDarkBg else TextMuted,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (selected) EmeraldPrimary else Color.Transparent)
                                        .clickable { onUpdateTarget(f) }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                } else if (item.status == ConversionItem.Status.COMPLETED) {
                    // Success details
                    val pluralSuffix = if (item.convertedFiles.size > 1) "s" else ""
                    Text(
                        text = "Successfully generated ${item.convertedFiles.size} file$pluralSuffix",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = SuccessGreen
                    )

                    // Share button
                    Button(
                        onClick = { ShareUtils.shareMultipleFiles(context, item.convertedFiles) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary.copy(alpha = 0.15f)),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = null, size = 14.dp, tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share", fontSize = 11.sp, color = EmeraldGlow, fontWeight = FontWeight.Bold)
                    }
                } else if (item.status == ConversionItem.Status.FAILED) {
                    Text(
                        text = item.errorMessage ?: "Failed to process",
                        fontSize = 12.sp,
                        color = ErrorRed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                // If loading, show mini progress percentage
                if (isItemProcessing) {
                    Text(
                        text = "${(item.progress * 100).toInt()}% Done",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldGlow
                    )
                }
            }
        }
    }
}

@Composable
fun FormatInstructionsPanel() {
    Card(
        colors = CardDefaults.cardColors(containerColor = SlateElevated),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Supported Native Conversions",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = TextLight
            )
            Spacer(modifier = Modifier.height(12.dp))

            val guides = listOf(
                Pair("PNG to PDF", "Generates layout-preserving PDF vectors instantly"),
                Pair("JPG to PNG", "Converts compressed JPG into transparency-ready PNG"),
                Pair("PNG to JPG", "Flattens transparent PNGs nicely onto white backboards"),
                Pair("WEBP to JPG/PNG", "Decodes web-optimized WEBP formats into standard assets"),
                Pair("PDF to Image", "Renders multi-page PDFs directly into separate crisp PNG/JPGs")
            )

            guides.forEach { (conversion, details) ->
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapCalls,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(conversion, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextLight)
                        Text(details, fontSize = 11.sp, color = TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(
    historyItems: List<ConversionHistory>,
    onShareFile: (File) -> Unit,
    onDeleteHistory: (ConversionHistory) -> Unit,
    onClearHistory: () -> Unit
) {
    var showConfirmClearDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Stats/Header with Clear Option
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Conversion History Log",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = TextLight
                )
                Text(
                    text = "${historyItems.size} Total saves",
                    fontSize = 12.sp,
                    color = TextMuted
                )
            }

            if (historyItems.isNotEmpty()) {
                IconButton(
                    onClick = { showConfirmClearDialog = true },
                    modifier = Modifier.testTag("clear_history_logs_button")
                ) {
                    Icon(imageVector = Icons.Default.DeleteOutline, contentDescription = "Wipe Logs", tint = ErrorRed)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (historyItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Outlined.FolderZip,
                        contentDescription = null,
                        tint = TextMuted.copy(alpha = 0.5f),
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("No conversions complete", fontWeight = FontWeight.Bold, color = TextMuted, fontSize = 15.sp)
                    Text("Completed files appear in this log", color = TextMuted.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(historyItems, key = { it.id }) { log ->
                    HistoryItemCard(
                        log = log,
                        onShare = onShareFile,
                        onDelete = { onDeleteHistory(log) }
                    )
                }
            }
        }
    }

    // Confirmation Wipe Dialog
    if (showConfirmClearDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmClearDialog = false },
            title = { Text("Wipe History?") },
            text = { Text("Are you sure you want to permanently delete all history logs and clear all converted output files from storage cache?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearHistory()
                        showConfirmClearDialog = false
                    }
                ) {
                    Text("Clear All", color = ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearDialog = false }) {
                    Text("Cancel", color = TextLight)
                }
            },
            containerColor = SlateElevated,
            textContentColor = TextMuted,
            titleContentColor = TextLight
        )
    }
}

@Composable
fun HistoryItemCard(
    log: ConversionHistory,
    onShare: (File) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val sdf = remember { SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault()) }
    val formattedDate = remember(log.timestamp) { sdf.format(Date(log.timestamp)) }

    Card(
        colors = CardDefaults.cardColors(containerColor = SlateElevated),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.5.dp, SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // File badges
                Surface(
                    color = if (log.status == "Completed") EmeraldPrimary.copy(alpha = 0.15f) else ErrorRed.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    Text(
                        text = "${log.originalType} ➜ ${log.targetType}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (log.status == "Completed") EmeraldGlow else ErrorRed,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = log.originalName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = TextLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedDate,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }

                IconButton(onClick = onDelete) {
                    Icon(imageVector = Icons.Default.DeleteOutline, contentDescription = "Delete Log", tint = TextMuted, modifier = Modifier.size(20.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (log.status == "Completed") {
                    val formattedOriginal = remember(log.originalSize) { Formatter.formatShortFileSize(context, log.originalSize) }
                    val formattedConverted = remember(log.convertedSize) { Formatter.formatShortFileSize(context, log.convertedSize) }
                    
                    Text(
                        text = "Size: $formattedOriginal ➜ $formattedConverted",
                        fontSize = 11.sp,
                        color = TextMuted
                    )

                    // Share option if file is verified
                    log.outputPath?.let { path ->
                        val file = File(path)
                        if (file.exists()) {
                            Button(
                                onClick = { onShare(file) },
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Share, contentDescription = null, size = 12.dp, tint = SlateDarkBg)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share", fontSize = 10.sp, color = SlateDarkBg, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text("Cache Expired", fontSize = 10.sp, color = TextMuted.copy(alpha = 0.5f))
                        }
                    }
                } else {
                    Text(
                        text = log.errorMessage ?: "Friction/Error occurred",
                        fontSize = 11.sp,
                        color = ErrorRed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = ErrorRed.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "Failed",
                            color = ErrorRed,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

// Icon Sizer helper for inline sizes
@Composable
fun Icon(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    size: androidx.compose.ui.unit.Dp,
    tint: androidx.compose.ui.graphics.Color = androidx.compose.material3.LocalContentColor.current
) {
    androidx.compose.material3.Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = androidx.compose.ui.Modifier.size(size)
    )
}
