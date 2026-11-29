package com.segarstok.feature.addbatch

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.segarstok.core.design.theme.*
import com.segarstok.core.ui.ViewModelFactory
import com.segarstok.domain.model.ProductCategory
import com.segarstok.ml.parser.CandidateConfidence
import com.segarstok.ml.parser.DateCandidate
import com.segarstok.ml.parser.DateContext
import com.segarstok.ml.parser.DateParseResult
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBatchScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AddBatchViewModel = viewModel(factory = ViewModelFactory.getInstance(LocalContext.current))
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var isOcrPickerExpanded by remember { mutableStateOf(true) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var unitExpanded by remember { mutableStateOf(false) }

    val unitOptions = listOf("pack", "pcs", "botol", "kg", "gram", "box")

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onImageSelected(uri, context)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        if (success && tempCameraUri != null) {
            viewModel.onImageSelected(tempCameraUri!!, context)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            val uri = createTempImageUri(context)
            tempCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            Toast.makeText(context, "Izin kamera diperlukan untuk mengambil foto label", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(uiState.isSavedSuccess) {
        if (uiState.isSavedSuccess) {
            onNavigateBack()
        }
    }

    if (showDatePickerDialog) {
        val initialMillis = remember(uiState.expiryDateString) {
            try {
                if (uiState.expiryDateString.isNotBlank()) {
                    val localDate = LocalDate.parse(uiState.expiryDateString.trim())
                    localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                } else null
            } catch (e: Exception) {
                null
            }
        }

        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    val selectedMillis = datePickerState.selectedDateMillis
                    if (selectedMillis != null) {
                        val selectedLocalDate = Instant.ofEpochMilli(selectedMillis)
                            .atZone(ZoneId.of("UTC"))
                            .toLocalDate()
                        viewModel.onExpiryDateChange(selectedLocalDate.toString())
                    }
                    showDatePickerDialog = false
                }) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Scaffold(
        containerColor = CanvasBackground,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Slate900
                        )
                    }
                },
                title = {
                    Text(
                        text = "Tambah Batch Baru",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = Slate900
                        )
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CanvasBackground,
                    titleContentColor = Slate900
                )
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.errorMessage != null) {
                Surface(
                    color = ExpiredBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ExpiredBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.errorMessage!!,
                        color = ExpiredText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Section 1: Informasi Produk
            Text(
                text = "Informasi Produk",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Slate900
                )
            )

            // Nama Produk *
            OutlinedTextField(
                value = uiState.productName,
                onValueChange = { viewModel.onProductNameChange(it) },
                label = { Text("Nama Produk *") },
                placeholder = { Text("Contoh: Ayam Cihuy") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryTeal,
                    unfocusedBorderColor = CardBorder
                )
            )

            // Kategori Produk Dropdown
            ExposedDropdownMenuBox(
                expanded = categoryExpanded,
                onExpandedChange = { categoryExpanded = !categoryExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = uiState.selectedCategory.label,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Kategori Produk") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryTeal,
                        unfocusedBorderColor = CardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                )

                ExposedDropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false }
                ) {
                    ProductCategory.entries.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat.label) },
                            onClick = {
                                viewModel.onCategoryChange(cat)
                                categoryExpanded = false
                            }
                        )
                    }
                }
            }

            // Pindai Label Kedaluwarsa Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = PrimaryTealLight,
                border = BorderStroke(1.dp, PrimaryTealContainer)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(PrimaryTeal),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Pindai Label Kedaluwarsa",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Slate900
                                    )
                                )
                                Text(
                                    text = "Foto label, tanggal terisi otomatis",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Slate500
                                    )
                                )
                            }
                        }
                        IconButton(onClick = { isOcrPickerExpanded = !isOcrPickerExpanded }) {
                            Icon(
                                imageVector = if (isOcrPickerExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Slate700
                            )
                        }
                    }

                    if (isOcrPickerExpanded) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val hasCameraPermission = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED

                                    if (hasCameraPermission) {
                                        val uri = createTempImageUri(context)
                                        tempCameraUri = uri
                                        cameraLauncher.launch(uri)
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("📷 Kamera")
                            }

                            OutlinedButton(
                                onClick = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, CardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate700)
                            ) {
                                Text("🖼️ Galeri")
                            }
                        }

                        // Display Image Preview if selected
                        if (uiState.selectedImageUri != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            ) {
                                AsyncImage(
                                    model = uiState.selectedImageUri,
                                    contentDescription = "Foto Label Produk",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            TextButton(onClick = { viewModel.clearSelectedImage() }) {
                                Text("Hapus Foto / Ulangi", color = ExpiredText)
                            }
                        }

                        // OCR Loading State
                        if (uiState.isOcrLoading) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = PrimaryTeal)
                                Text("Mengekstrak teks label dengan ML Kit...", style = MaterialTheme.typography.bodySmall, color = Slate700)
                            }
                        }

                        if (uiState.ocrErrorMessage != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = uiState.ocrErrorMessage!!,
                                color = ExpiredText,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // Section 2: Hasil Pindai OCR (if OCR raw text or candidates available)
            if (uiState.ocrRawText != null) {
                Text(
                    text = "Hasil Pindai OCR",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Slate900
                    )
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "TEKS MENTAH",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = Slate500,
                                fontSize = 11.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.ocrRawText!!,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = Slate900
                            )
                        )
                    }
                }

                Text(
                    text = "Kandidat tanggal terdeteksi",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = Slate500,
                        fontWeight = FontWeight.Medium
                    )
                )

                OcrCandidateSection(
                    dateParseResult = uiState.dateParseResult,
                    selectedCandidate = uiState.selectedCandidate,
                    onCandidateSelected = { candidate ->
                        viewModel.onSelectCandidate(candidate)
                    }
                )
            }

            // Section 3: Detail Stok
            Text(
                text = "Detail Stok",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Slate900
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = uiState.quantity,
                    onValueChange = { viewModel.onQuantityChange(it) },
                    label = { Text("Jumlah Stok *") },
                    placeholder = { Text("Jumlah") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryTeal,
                        unfocusedBorderColor = CardBorder
                    )
                )

                // Satuan Dropdown
                ExposedDropdownMenuBox(
                    expanded = unitExpanded,
                    onExpandedChange = { unitExpanded = !unitExpanded },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = uiState.unit,
                        onValueChange = { viewModel.onUnitChange(it) },
                        label = { Text("Satuan") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitExpanded) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryTeal,
                            unfocusedBorderColor = CardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(),
                        singleLine = true
                    )

                    ExposedDropdownMenu(
                        expanded = unitExpanded,
                        onDismissRequest = { unitExpanded = false }
                    ) {
                        unitOptions.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt) },
                                onClick = {
                                    viewModel.onUnitChange(opt)
                                    unitExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Tanggal Kedaluwarsa *
            OutlinedTextField(
                value = uiState.expiryDateString,
                onValueChange = { viewModel.onExpiryDateChange(it) },
                label = { Text("Tanggal Kedaluwarsa *") },
                placeholder = { Text("YYYY-MM-DD") },
                trailingIcon = {
                    IconButton(onClick = { showDatePickerDialog = true }) {
                        Icon(Icons.Default.DateRange, contentDescription = "Pilih dari Kalender", tint = Slate500)
                    }
                },
                supportingText = {
                    val statusText = when (uiState.dateEntryMethod) {
                        "OCR_CONFIRMED" -> "✓ Dikonfirmasi dari OCR ML Kit"
                        "OCR_SCANNED" -> "Terisi dari OCR, belum dikonfirmasi"
                        else -> "✍️ Input manual"
                    }
                    val statusColor = when (uiState.dateEntryMethod) {
                        "OCR_CONFIRMED" -> NormalText
                        "OCR_SCANNED" -> WarningText
                        else -> Slate500
                    }
                    Text(statusText, style = MaterialTheme.typography.labelSmall, color = statusColor)
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryTeal,
                    unfocusedBorderColor = CardBorder
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = uiState.purchasePrice,
                    onValueChange = { viewModel.onPurchasePriceChange(it) },
                    label = { Text("Harga Beli / Unit (Rp)") },
                    placeholder = { Text("0") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryTeal,
                        unfocusedBorderColor = CardBorder
                    )
                )
                OutlinedTextField(
                    value = uiState.sellingPrice,
                    onValueChange = { viewModel.onSellingPriceChange(it) },
                    label = { Text("Harga Jual Normal (Rp)") },
                    placeholder = { Text("0") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryTeal,
                        unfocusedBorderColor = CardBorder
                    )
                )
            }

            OutlinedTextField(
                value = uiState.notes,
                onValueChange = { viewModel.onNotesChange(it) },
                label = { Text("Catatan / Kondisi Penyimpanan") },
                placeholder = { Text("Opsional") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryTeal,
                    unfocusedBorderColor = CardBorder
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Bottom Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate700)
                ) {
                    Text(
                        text = "Batal",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                    )
                }

                Button(
                    onClick = { viewModel.saveBatch() },
                    enabled = !uiState.isLoading,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                ) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Text(
                            text = "Simpan Batch",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = Color.White
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrCandidateSection(
    dateParseResult: DateParseResult,
    selectedCandidate: DateCandidate?,
    onCandidateSelected: (DateCandidate) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (dateParseResult) {
            is DateParseResult.Candidates -> {
                dateParseResult.items.forEach { candidate ->
                    CandidateCard(
                        candidate = candidate,
                        isSelected = selectedCandidate == candidate,
                        onSelect = { onCandidateSelected(candidate) }
                    )
                }
            }
            is DateParseResult.Ambiguous -> {
                Surface(
                    color = ExpiredBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ExpiredBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "⚠️ Format Tanggal Ambigu",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = ExpiredText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = dateParseResult.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = ExpiredText
                        )
                    }
                }

                dateParseResult.items.forEach { candidate ->
                    CandidateCard(
                        candidate = candidate,
                        isSelected = selectedCandidate == candidate,
                        onSelect = { onCandidateSelected(candidate) }
                    )
                }
            }
            is DateParseResult.NoCandidate -> {
                Surface(
                    color = SurfaceVariantLight,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ℹ️ Parser tidak menemukan kandidat tanggal pada label. Silakan pilih tanggal secara manual pada form.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate700
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateCard(
    candidate: DateCandidate,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val formatter = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale("id", "ID"))
    val formattedDateStr = try { candidate.date.format(formatter) } catch (e: Exception) { candidate.date.toString() }

    val isExpiry = candidate.context == DateContext.EXPIRY

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, if (isSelected) PrimaryTeal else CardBorder),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formattedDateStr,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Slate900
                    )
                )

                // Context Badge
                val (contextLabel, bgColor, borderColor, textColor) = when (candidate.context) {
                    DateContext.EXPIRY -> Quadruple("Kedaluwarsa (EXP)", NormalBg, NormalBorder, NormalText)
                    DateContext.PRODUCTION -> Quadruple("Produksi (MFG)", SurfaceVariantLight, CardBorder, Slate500)
                    DateContext.UNKNOWN -> Quadruple("Konteks Tidak Diketahui", SurfaceVariantLight, CardBorder, Slate500)
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(bgColor)
                        .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = contextLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        color = textColor
                    )
                }
            }

            Text(
                text = "Teks mentah \"${candidate.rawText}\" · ${candidate.matchedFormat} · Keyakinan ${when(candidate.confidence) { CandidateConfidence.HIGH -> "tinggi"; CandidateConfidence.MEDIUM -> "sedang"; CandidateConfidence.LOW -> "rendah" }}",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = Slate500,
                    fontSize = 12.sp
                )
            )

            // Warning Box matching screenshot
            val warningMessage = when {
                candidate.context == DateContext.PRODUCTION -> "Ini tanggal produksi, bukan kedaluwarsa."
                candidate.warnings.isNotEmpty() -> candidate.warnings.first()
                else -> null
            }

            val infoMessage = if (candidate.rawText.length == 6 && !candidate.rawText.contains(Regex("[/-]"))) {
                "Format 6 digit tanpa pemisah, diasumsikan ${candidate.date.monthValue}/${candidate.date.dayOfMonth}/${candidate.date.year}. Tanggal lebih akhir dalam pasangan."
            } else null

            val displayWarning = infoMessage ?: warningMessage

            if (displayWarning != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(WarningBg)
                        .border(1.dp, WarningBorder, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = displayWarning,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = WarningText,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (isSelected) {
                Button(
                    onClick = onSelect,
                    modifier = Modifier.align(Alignment.End),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("✓ Tanggal Terpilih", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                }
            } else {
                if (isExpiry) {
                    Button(
                        onClick = onSelect,
                        modifier = Modifier.align(Alignment.End),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Gunakan Tanggal Ini", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                } else {
                    OutlinedButton(
                        onClick = onSelect,
                        modifier = Modifier.align(Alignment.End),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate700)
                    ) {
                        Text("Gunakan Tanggal Ini", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun createTempImageUri(context: Context): Uri {
    val tempFile = File.createTempFile(
        "segarstok_ocr_${System.currentTimeMillis()}",
        ".jpg",
        context.cacheDir
    )
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        tempFile
    )
}
