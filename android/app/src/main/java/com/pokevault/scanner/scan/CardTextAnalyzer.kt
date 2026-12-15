package com.pokevault.scanner.scan

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.pokevault.core.CardHints
import com.pokevault.core.OcrLine
import com.pokevault.core.OcrParser

/**
 * Lee el texto de cada fotograma con ML Kit (dentro del móvil, sin conexión)
 * y entrega lo que reconoce de la carta: nombre, PS y número.
 *
 * Solo se tiene en cuenta el texto de la franja central, donde está el marco de la carta.
 */
class CardTextAnalyzer(
    private val isPaused: () -> Boolean,
    private val onHints: (CardHints) -> Unit,
) : ImageAnalysis.Analyzer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    @Volatile private var busy = false
    private var lastRun = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val media = imageProxy.image
        if (busy || isPaused() || media == null || now - lastRun < 250) {
            imageProxy.close()
            return
        }
        busy = true
        lastRun = now
        val rotation = imageProxy.imageInfo.rotationDegrees
        val upright = rotation == 90 || rotation == 270
        val width = if (upright) imageProxy.height else imageProxy.width
        val input = InputImage.fromMediaImage(media, rotation)
        recognizer.process(input)
            .addOnSuccessListener { text ->
                // Franja central horizontal: descarta texto de fuera del marco.
                val left = width * 0.08f
                val right = width * 0.92f
                val lines = text.textBlocks.flatMap { it.lines }.filter { line ->
                    val box = line.boundingBox ?: return@filter false
                    box.centerX() in left.toInt()..right.toInt()
                }
                if (lines.isNotEmpty()) {
                    val boxes = lines.mapNotNull { it.boundingBox }
                    val top = boxes.minOf { it.top }.toFloat()
                    val bottom = boxes.maxOf { it.bottom }.toFloat()
                    val span = (bottom - top).coerceAtLeast(1f)
                    val ocr = lines.sortedBy { it.boundingBox?.top ?: 0 }.map { line ->
                        val y = (line.boundingBox?.top ?: 0).toFloat()
                        // Posición relativa dentro del bloque de texto de la carta (0 arriba, 1 abajo).
                        OcrLine(line.text, if (span < 50f) null else (y - top) / span)
                    }
                    val hints = OcrParser.parse(ocr)
                    if (!hints.isEmpty) onHints(hints)
                }
            }
            .addOnCompleteListener {
                busy = false
                imageProxy.close()
            }
    }

    fun close() = recognizer.close()
}
