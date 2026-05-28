package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ConversionHistory
import com.example.data.ConversionRepository
import com.example.util.FileConverterHelper
import com.example.util.SelectedFileDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class ConversionItem(
    val id: String = UUID.randomUUID().toString(),
    val fileDetails: SelectedFileDetails,
    val targetFormat: String, // "PDF", "PNG", "JPG"
    val status: Status = Status.QUEUED,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val convertedFiles: List<File> = emptyList()
) {
    enum class Status {
        QUEUED, PROCESSING, COMPLETED, FAILED
    }
}

class ConverterViewModel(private val repository: ConversionRepository) : ViewModel() {

    // Selected files queued for conversion
    private val _conversionQueue = MutableStateFlow<List<ConversionItem>>(emptyList())
    val conversionQueue: StateFlow<List<ConversionItem>> = _conversionQueue.asStateFlow()

    // Global selected bulk target format
    private val _bulkTargetFormat = MutableStateFlow("PDF")
    val bulkTargetFormat: StateFlow<String> = _bulkTargetFormat.asStateFlow()

    // Database conversion history
    val conversionHistory: StateFlow<List<ConversionHistory>> = repository.allHistory
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _isProcessingActive = MutableStateFlow(false)
    val isProcessingActive: StateFlow<Boolean> = _isProcessingActive.asStateFlow()

    /**
     * Set the target format for all pending items in queue
     */
    fun setBulkTargetFormat(format: String) {
        _bulkTargetFormat.value = format
        _conversionQueue.value = _conversionQueue.value.map { item ->
            if (item.status == ConversionItem.Status.QUEUED) {
                item.copy(targetFormat = getValidTargetFormat(item.fileDetails.extension, format))
            } else {
                item
            }
        }
    }

    /**
     * Get valid target format based on input extension
     */
    private fun getValidTargetFormat(inputExt: String, desiredTarget: String): String {
        return when (inputExt) {
            "pdf" -> if (desiredTarget == "PDF") "PNG" else desiredTarget // PDFs can only convert to image formats
            "png", "jpg", "jpeg", "webp" -> desiredTarget // Images can convert to PDF or cross-formats
            else -> desiredTarget
        }
    }

    /**
     * Add multiple Uris to the queue
     */
    fun addFilesToQueue(context: Context, uris: List<Uri>) {
        viewModelScope.launch(Dispatchers.IO) {
            val items = uris.mapNotNull { uri ->
                val details = FileConverterHelper.getFileDetails(context, uri)
                details?.let {
                    val initialTarget = getValidTargetFormat(it.extension, _bulkTargetFormat.value)
                    ConversionItem(
                        fileDetails = it,
                        targetFormat = initialTarget
                    )
                }
            }
            withContext(Dispatchers.Main) {
                // Merge into current active queue
                _conversionQueue.value = _conversionQueue.value + items
            }
        }
    }

    /**
     * Update target format for a specific item in the queue
     */
    fun updateItemTargetFormat(itemId: String, format: String) {
        _conversionQueue.value = _conversionQueue.value.map { item ->
            if (item.id == itemId) {
                item.copy(targetFormat = format)
            } else {
                item
            }
        }
    }

    /**
     * Remove an item from the conversion queue
     */
    fun removeItem(itemId: String) {
        _conversionQueue.value = _conversionQueue.value.filter { it.id != itemId }
    }

    /**
     * Clear the whole queue
     */
    fun clearQueue() {
        _conversionQueue.value = emptyList()
    }

    /**
     * Run conversion process on all queued items
     */
    fun processQueue(context: Context) {
        if (_conversionQueue.value.isEmpty() || _isProcessingActive.value) return

        viewModelScope.launch(Dispatchers.IO) {
            _isProcessingActive.value = true

            // Gather items currently in QUEUED status
            val itemsToProcess = _conversionQueue.value.filter { it.status == ConversionItem.Status.QUEUED }

            for (item in itemsToProcess) {
                // Mark item as processing
                updateItemStatus(item.id, ConversionItem.Status.PROCESSING, progress = 0.2f)

                try {
                    val ext = item.fileDetails.extension
                    val target = item.targetFormat.lowercase()
                    val outputFiles = mutableListOf<File>()

                    when {
                        // 1. PDF to Image
                        ext == "pdf" -> {
                            updateItemStatus(item.id, ConversionItem.Status.PROCESSING, progress = 0.4f)
                            val images = FileConverterHelper.convertPdfToImages(
                                context = context,
                                inputUri = item.fileDetails.uri,
                                originalName = item.fileDetails.name,
                                targetFormat = target
                            )
                            outputFiles.addAll(images)
                        }

                        // 2. Image to PDF
                        target == "pdf" -> {
                            updateItemStatus(item.id, ConversionItem.Status.PROCESSING, progress = 0.5f)
                            val pdf = FileConverterHelper.convertImageToPdf(
                                context = context,
                                inputUri = item.fileDetails.uri,
                                originalName = item.fileDetails.name
                            )
                            outputFiles.add(pdf)
                        }

                        // 3. Image to Image (PNG, JPG, etc.)
                        else -> {
                            updateItemStatus(item.id, ConversionItem.Status.PROCESSING, progress = 0.5f)
                            val img = FileConverterHelper.convertImageToImage(
                                context = context,
                                inputUri = item.fileDetails.uri,
                                originalName = item.fileDetails.name,
                                targetFormat = target
                            )
                            outputFiles.add(img)
                        }
                    }

                    updateItemStatus(
                        itemId = item.id,
                        status = ConversionItem.Status.COMPLETED,
                        progress = 1.0f,
                        convertedFiles = outputFiles
                    )

                    // Write to Room Local History
                    for (file in outputFiles) {
                        repository.insert(
                            ConversionHistory(
                                originalName = item.fileDetails.name,
                                originalType = item.fileDetails.extension.uppercase(),
                                targetType = item.targetFormat,
                                originalSize = item.fileDetails.size,
                                convertedSize = file.length(),
                                status = "Completed",
                                outputPath = file.absolutePath
                            )
                        )
                    }

                } catch (e: Exception) {
                    e.printStackTrace()
                    updateItemStatus(
                        itemId = item.id,
                        status = ConversionItem.Status.FAILED,
                        progress = 0f,
                        error = e.localizedMessage ?: "Conversion error occurred"
                    )

                    // Save failure to history
                    repository.insert(
                        ConversionHistory(
                            originalName = item.fileDetails.name,
                            originalType = item.fileDetails.extension.uppercase(),
                            targetType = item.targetFormat,
                            originalSize = item.fileDetails.size,
                            convertedSize = 0L,
                            status = "Failed",
                            errorMessage = e.localizedMessage ?: "Unknown conversion failure"
                        )
                    )
                }
            }

            _isProcessingActive.value = false
        }
    }

    private suspend fun updateItemStatus(
        itemId: String,
        status: ConversionItem.Status,
        progress: Float,
        error: String? = null,
        convertedFiles: List<File> = emptyList()
    ) {
        withContext(Dispatchers.Main) {
            _conversionQueue.value = _conversionQueue.value.map { item ->
                if (item.id == itemId) {
                    item.copy(
                        status = status,
                        progress = progress,
                        errorMessage = error,
                        convertedFiles = convertedFiles
                    )
                } else {
                    item
                }
            }
        }
    }

    /**
     * Delete a single history log and its converted cached files
     */
    fun deleteHistoryItem(item: ConversionHistory) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteById(item.id)
            // Delete backing temporary file
            item.outputPath?.let { path ->
                val file = File(path)
                if (file.exists()) {
                    file.delete()
                }
            }
        }
    }

    /**
     * Clear all database history logs and wipe all corresponding output cache files
     */
    fun clearAllHistory(historyList: List<ConversionHistory>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearAll()
            for (item in historyList) {
                item.outputPath?.let { path ->
                    val file = File(path)
                    if (file.exists()) {
                        file.delete()
                    }
                }
            }
        }
    }
}

class ConverterViewModelFactory(private val repository: ConversionRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ConverterViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ConverterViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
