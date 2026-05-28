package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

object FileConverterHelper {

    /**
     * Get details of a file Uri (name, size, extension)
     */
    fun getFileDetails(context: Context, uri: Uri): SelectedFileDetails? {
        var name = ""
        var size = 0L
        val contentResolver = context.contentResolver

        // Try openable columns first
        val cursor = contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = it.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex != -1) name = it.getString(nameIndex) ?: ""
                if (sizeIndex != -1) size = it.getLong(sizeIndex)
            }
        }

        if (name.isEmpty()) {
            name = uri.lastPathSegment ?: "unknown_file"
        }

        // Detect extension
        var extension = ""
        val mimeType = contentResolver.getType(uri)
        if (mimeType != null) {
            extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: ""
        }

        if (extension.isEmpty() && name.contains(".")) {
            extension = name.substringAfterLast(".").lowercase()
        }

        return SelectedFileDetails(
            uri = uri,
            name = name,
            size = size,
            extension = extension.lowercase(),
            mimeType = mimeType ?: "application/octet-stream"
        )
    }

    /**
     * Convert an image (PNG, JPG, WEBP) to PDF
     */
    fun convertImageToPdf(context: Context, inputUri: Uri, originalName: String): File {
        val contentResolver = context.contentResolver
        val inputStream: InputStream = contentResolver.openInputStream(inputUri)
            ?: throw IllegalArgumentException("Could not open input file stream")

        val bitmap = BitmapFactory.decodeStream(inputStream)
            ?: throw IllegalArgumentException("Failed to decode image bitmap")

        inputStream.close()

        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, 1).create()
        val page = pdfDocument.startPage(pageInfo)

        // Draw image bitmap onto PDF canvas
        page.canvas.drawBitmap(bitmap, 0f, 0f, null)
        pdfDocument.finishPage(page)

        // Recycle bitmap to free native memory
        bitmap.recycle()

        // Create temporary output file in cache directory
        val baseName = originalName.substringBeforeLast(".")
        val outputFile = File(context.cacheDir, "${baseName}_${UUID.randomUUID().hashCode().coerceAtLeast(0)}.pdf")
        val outputStream = FileOutputStream(outputFile)
        pdfDocument.writeTo(outputStream)
        pdfDocument.close()
        outputStream.close()

        return outputFile
    }

    /**
     * Convert image to another image format (PNG, JPG)
     */
    fun convertImageToImage(context: Context, inputUri: Uri, originalName: String, targetFormat: String): File {
        val contentResolver = context.contentResolver
        val inputStream: InputStream = contentResolver.openInputStream(inputUri)
            ?: throw IllegalArgumentException("Could not open input file stream")

        val bitmap = BitmapFactory.decodeStream(inputStream)
            ?: throw IllegalArgumentException("Failed to decode image bitmap")

        inputStream.close()

        val baseName = originalName.substringBeforeLast(".")
        val extension = targetFormat.lowercase()
        val outputFile = File(context.cacheDir, "${baseName}_${UUID.randomUUID().hashCode().coerceAtLeast(0)}.$extension")
        val outputStream = FileOutputStream(outputFile)

        val compressFormat = if (extension == "png") {
            Bitmap.CompressFormat.PNG
        } else {
            Bitmap.CompressFormat.JPEG
        }

        // Handle possible alpha channel removal when converting transparency (PNG/WEBP) to JPG
        val processedBitmap = if (compressFormat == Bitmap.CompressFormat.JPEG && bitmap.hasAlpha()) {
            val newBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(newBitmap)
            canvas.drawColor(Color.WHITE) // draw white background
            canvas.drawBitmap(bitmap, 0f, 0f, null)
            bitmap.recycle()
            newBitmap
        } else {
            bitmap
        }

        processedBitmap.compress(compressFormat, 95, outputStream)
        outputStream.close()
        processedBitmap.recycle()

        return outputFile
    }

    /**
     * Convert PDF to multiple images (PNG or JPG)
     * Returns a list of generated image files, one per page
     */
    fun convertPdfToImages(context: Context, inputUri: Uri, originalName: String, targetFormat: String): List<File> {
        val contentResolver = context.contentResolver
        val tempPdfFile = File(context.cacheDir, "temp_render_${UUID.randomUUID()}.pdf")

        // Copy content stream to physical file for PdfRenderer
        contentResolver.openInputStream(inputUri)?.use { input ->
            FileOutputStream(tempPdfFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalArgumentException("Could not open input PDF stream")

        val results = mutableListOf<File>()
        try {
            val pfd = ParcelFileDescriptor.open(tempPdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            val pageCount = renderer.pageCount

            val baseName = originalName.substringBeforeLast(".")
            val extension = targetFormat.lowercase()

            for (i in 0 until pageCount) {
                val page = renderer.openPage(i)
                
                // Keep dimensions reasonable, but clear
                val width = page.width * 2
                val height = page.height * 2
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                
                // Clear canvas with white before rendering
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()

                val filename = if (pageCount > 1) {
                    "${baseName}_page_${i + 1}_${UUID.randomUUID().hashCode().coerceAtLeast(0)}.$extension"
                } else {
                    "${baseName}_${UUID.randomUUID().hashCode().coerceAtLeast(0)}.$extension"
                }
                
                val outputFile = File(context.cacheDir, filename)
                val outStream = FileOutputStream(outputFile)
                
                val compressFormat = if (extension == "png") {
                    Bitmap.CompressFormat.PNG
                } else {
                    Bitmap.CompressFormat.JPEG
                }
                
                bitmap.compress(compressFormat, 92, outStream)
                outStream.close()
                bitmap.recycle()
                
                results.add(outputFile)
            }
            renderer.close()
            pfd.close()
        } finally {
            if (tempPdfFile.exists()) {
                tempPdfFile.delete()
            }
        }

        return results
    }
}

data class SelectedFileDetails(
    val uri: Uri,
    val name: String,
    val size: Long,
    val extension: String,
    val mimeType: String
)
