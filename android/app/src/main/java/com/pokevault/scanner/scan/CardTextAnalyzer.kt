package com.pokevault.scanner.scan

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.pokevault.core.Area
import com.pokevault.core.CardHints
import com.pokevault.core.OcrLine
import com.pokevault.core.OcrParser
import com.pokevault.core.Pixels
import com.pokevault.core.ScanGeometry

/**
 * Lee el texto de cada fotograma con ML Kit (dentro del móvil, sin conexión)
 * y entrega lo que reconoce de la carta: nombre, PS y número.
 *
 * Hace dos lecturas: la carta entera a tamaño medio, para el nombre, y la franja de abajo
 * con todo el detalle de la cámara, para el número, que es muy pequeño.
 */
class CardTextAnalyzer(
    private val isPaused: () -> Boolean,
    private val onHints: (CardHints) -> Unit,
) : ImageAnalysis.Analyzer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var lastRun = 0L

    /** Ancho entre alto de la vista de la cámara, para saber dónde cae el marco. */
    @Volatile var viewAspect = 0.75f

    /** Última foto de la carta, con [MARGIN] de sobra por cada lado del marco. */
    @Volatile private var lastCard: Bitmap? = null

    // Se ejecuta en el hilo propio de la cámara, así que puede esperar a cada lectura.
    override fun analyze(imageProxy: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if (isPaused() || now - lastRun < 200) {
            imageProxy.close()
            return
        }
        lastRun = now
        val hints = try {
            read(imageProxy.toBitmap(), imageProxy.imageInfo.rotationDegrees)
        } catch (e: Exception) {
            null
        } finally {
            imageProxy.close()
        }
        if (hints != null && !isPaused()) onHints(hints)
    }

    internal fun read(frame: Bitmap, rotation: Int): CardHints {
        val sideways = rotation == 90 || rotation == 270
        val w = if (sideways) frame.height else frame.width
        val h = if (sideways) frame.width else frame.height
        val guide = ScanGeometry.guide(w, h, viewAspect)

        val card = crop(frame, ScanGeometry.grow(guide, MARGIN), rotation, 1100, 1f)
        lastCard = card
        val cardLines = lines(recognize(card), card.height)
        val first = OcrParser.parse(cardLines)
        if (first.number != null && first.total != null) return first

        val strip = crop(frame, ScanGeometry.numberStrip(guide), rotation, 1700, 2f)
        return OcrParser.parse(cardLines, recognize(strip).textBlocks.flatMap { it.lines }.map { OcrLine(it.text) })
    }

    private fun recognize(b: Bitmap): Text = Tasks.await(recognizer.process(InputImage.fromBitmap(b, 0)))

    private fun lines(text: Text, height: Int): List<OcrLine> {
        val all = text.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }.sortedBy { it.boundingBox!!.top }
        if (all.isEmpty()) return emptyList()
        val top = all.first().boundingBox!!.top.toFloat()
        val span = all.maxOf { it.boundingBox!!.bottom } - top
        return all.map {
            // Posición dentro del texto de la carta (0 arriba, 1 abajo), si se ve casi entera.
            // Si solo se ha leído un trozo, la posición dentro del marco.
            val y = it.boundingBox!!.top.toFloat()
            OcrLine(it.text, if (span > height * 0.5f) (y - top) / span else y / height)
        }
    }

    /** Recorta una zona de la imagen, la pone derecha y la deja con [targetW] de ancho sin ampliarla más de [maxZoom]. */
    private fun crop(src: Bitmap, upright: Area, rotation: Int, targetW: Int, maxZoom: Float): Bitmap {
        val a = ScanGeometry.toSensor(upright, rotation, src.width, src.height).clip(src.width, src.height)
        val width = if (rotation == 90 || rotation == 270) a.height else a.width
        val scale = minOf(targetW.toFloat() / width, maxZoom)
        val m = Matrix().apply { postRotate(rotation.toFloat()); postScale(scale, scale) }
        return Bitmap.createBitmap(src, a.left, a.top, a.width, a.height, m, true)
    }

    /** La última carta vista, para comparar su dibujo. */
    fun cardPhoto(): Pixels? = lastCard?.toPixels()

    // El lector no se cierra aquí si aún hay una lectura en marcha: ML Kit lo gestiona y la siguiente falla sin más.
    fun close() = recognizer.close()

    companion object {
        /** Lo que se deja alrededor del marco, por si la carta no está bien centrada. */
        const val MARGIN = 0.15f

        /** Ancho de la carta en la foto cuando llena justo el marco. */
        const val CARD_FRACTION = 1f / (1f + 2 * MARGIN)
    }
}

fun Bitmap.toPixels(): Pixels {
    val out = IntArray(width * height)
    getPixels(out, 0, width, 0, 0, width, height)
    return Pixels(width, height, out)
}
