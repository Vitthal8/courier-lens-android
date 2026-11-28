package com.example.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrScanResult(
    val extractedShipment: ExtractedShipment,
    val uprightBitmap: Bitmap?,
    val detectedLines: List<OcrDetectedLine>,
    val appliedRotationDegrees: Int = 0
)

class CourierOcrEngine {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun processBitmapWithOrientation(
        bitmap: Bitmap,
        serialIndex: Int,
        templateConfig: OcrTemplateConfig? = null
    ): OcrScanResult {
        val autoRotate = templateConfig?.autoRotateSideways ?: true
        val anglesToTry = if (autoRotate) listOf(0, 90, 270, 180) else listOf(0)

        var bestResult: OcrScanResult? = null
        var bestScore = -1

        for (angle in anglesToTry) {
            val rotatedBmp = if (angle == 0) bitmap else rotateBitmap(bitmap, angle)
            val passResult = runSingleOcrPass(rotatedBmp, serialIndex, templateConfig, angle)
            val score = LogisticsDataExtractor.scoreExtractionQuality(passResult.extractedShipment)

            if (score > bestScore) {
                bestScore = score
                bestResult = passResult
            }

            // Early exit if 0° already extracted a strong complete shipment (AWB/Phone + PIN + Name)
            if (angle == 0 && score >= 95) {
                break
            }
        }

        return bestResult ?: runSingleOcrPass(bitmap, serialIndex, templateConfig, 0)
    }

    suspend fun processBitmap(
        bitmap: Bitmap,
        serialIndex: Int,
        templateConfig: OcrTemplateConfig? = null
    ): ExtractedShipment {
        return processBitmapWithOrientation(bitmap, serialIndex, templateConfig).extractedShipment
    }

    suspend fun processUriWithOrientation(
        context: Context,
        uri: Uri,
        serialIndex: Int,
        templateConfig: OcrTemplateConfig? = null
    ): OcrScanResult {
        val decoded = decodeBitmapFromUri(context, uri)
        if (decoded != null) {
            return processBitmapWithOrientation(decoded, serialIndex, templateConfig)
        }
        val fallbackImage = InputImage.fromFilePath(context, uri)
        val extracted = processInputImage(fallbackImage, serialIndex, templateConfig)
        return OcrScanResult(
            extractedShipment = extracted,
            uprightBitmap = null,
            detectedLines = extracted.structuredLines,
            appliedRotationDegrees = 0
        )
    }

    suspend fun processUri(
        context: Context,
        uri: Uri,
        serialIndex: Int,
        templateConfig: OcrTemplateConfig? = null
    ): ExtractedShipment {
        return processUriWithOrientation(context, uri, serialIndex, templateConfig).extractedShipment
    }

    private suspend fun runSingleOcrPass(
        bitmap: Bitmap,
        serialIndex: Int,
        templateConfig: OcrTemplateConfig?,
        rotationApplied: Int
    ): OcrScanResult {
        val imgWidth = bitmap.width.coerceAtLeast(1).toFloat()
        val imgHeight = bitmap.height.coerceAtLeast(1).toFloat()
        val inputImage = InputImage.fromBitmap(bitmap, 0)

        var rawText = ""
        val rawLinesWithBoxes = mutableListOf<OcrDetectedLine>()

        try {
            val visionText = recognizeVisionText(inputImage)
            // Sort all lines top-to-bottom (with small vertical tolerance for same-row text)
            val allLines = mutableListOf<Text.Line>()
            for (block in visionText.textBlocks) {
                allLines.addAll(block.lines)
            }

            val sortedLines = allLines.sortedWith { a, b ->
                val boxA = a.boundingBox
                val boxB = b.boundingBox
                if (boxA != null && boxB != null) {
                    val dy = boxA.top - boxB.top
                    val avgHeight = ((boxA.height() + boxB.height()) / 2).coerceAtLeast(10)
                    if (kotlin.math.abs(dy) > avgHeight / 2) {
                        dy
                    } else {
                        boxA.left - boxB.left
                    }
                } else {
                    0
                }
            }

            sortedLines.forEachIndexed { idx, line ->
                val text = line.text.trim()
                if (text.isNotEmpty()) {
                    val box = line.boundingBox
                    val leftRatio = if (box != null) (box.left / imgWidth).coerceIn(0f, 1f) else 0.05f
                    val topRatio = if (box != null) (box.top / imgHeight).coerceIn(0f, 1f) else (idx * 0.08f).coerceAtMost(0.9f)
                    val rightRatio = if (box != null) (box.right / imgWidth).coerceIn(0f, 1f) else 0.95f
                    val bottomRatio = if (box != null) (box.bottom / imgHeight).coerceIn(0f, 1f) else ((idx + 1) * 0.08f).coerceAtMost(1f)

                    rawLinesWithBoxes.add(
                        OcrDetectedLine(
                            index = idx,
                            text = text,
                            leftRatio = leftRatio,
                            topRatio = topRatio,
                            rightRatio = rightRatio,
                            bottomRatio = bottomRatio
                        )
                    )
                }
            }

            rawText = if (rawLinesWithBoxes.isNotEmpty()) {
                rawLinesWithBoxes.joinToString("\n") { it.text }
            } else {
                visionText.text
            }
        } catch (e: Exception) {
            val errorMsg = e.localizedMessage ?: "OCR module initializing"
            rawText = if (errorMsg.contains("Waiting for the text optional module", ignoreCase = true)) {
                "Waiting for OCR model initialization. Please tap shutter again in a moment."
            } else {
                "OCR Scan note: $errorMsg"
            }
        }

        val extracted = LogisticsDataExtractor.extract(
            rawText = rawText,
            fallbackSerialIndex = serialIndex,
            structuredLines = rawLinesWithBoxes,
            templateConfig = templateConfig
        )

        return OcrScanResult(
            extractedShipment = extracted,
            uprightBitmap = bitmap,
            detectedLines = extracted.structuredLines,
            appliedRotationDegrees = rotationApplied
        )
    }

    suspend fun processInputImage(
        image: InputImage,
        serialIndex: Int,
        templateConfig: OcrTemplateConfig? = null
    ): ExtractedShipment {
        val rawText = try {
            recognizeVisionText(image).text
        } catch (e: Exception) {
            val errorMsg = e.localizedMessage ?: "OCR module initializing"
            if (errorMsg.contains("Waiting for the text optional module", ignoreCase = true)) {
                "Waiting for OCR model initialization. Please tap shutter again in a moment."
            } else {
                "OCR Scan note: $errorMsg"
            }
        }

        return LogisticsDataExtractor.extract(
            rawText = rawText,
            fallbackSerialIndex = serialIndex,
            templateConfig = templateConfig
        )
    }

    private suspend fun recognizeVisionText(image: InputImage): Text {
        return suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    continuation.resume(visionText)
                }
                .addOnFailureListener { exception ->
                    continuation.resumeWithException(exception)
                }
        }
    }

    private fun rotateBitmap(source: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return source
        return try {
            val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } catch (_: Exception) {
            source
        }
    }

    private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun close() {
        recognizer.close()
    }
}
