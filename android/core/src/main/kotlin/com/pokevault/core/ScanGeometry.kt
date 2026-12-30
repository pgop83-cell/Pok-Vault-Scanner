package com.pokevault.core

/** Rectángulo en píxeles: izquierda, arriba, derecha, abajo. */
data class Area(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top

    fun clip(w: Int, h: Int) = Area(left.coerceIn(0, w), top.coerceIn(0, h), right.coerceIn(0, w), bottom.coerceIn(0, h))
}

/** Dónde cae el marco de la pantalla dentro de la imagen de la cámara. */
object ScanGeometry {
    /** Ancho del marco respecto a la pantalla de la cámara. */
    const val GUIDE_WIDTH = 0.74f
    private const val CARD = 63f / 88f

    /** Marco en una imagen derecha de [w]x[h] que llena (recortando) una vista de proporción [viewAspect] (ancho/alto). */
    fun guide(w: Int, h: Int, viewAspect: Float): Area {
        val visibleW: Float
        val visibleH: Float
        if (w.toFloat() / h > viewAspect) { visibleH = h.toFloat(); visibleW = h * viewAspect } else { visibleW = w.toFloat(); visibleH = w / viewAspect }
        val gw = minOf(visibleW * GUIDE_WIDTH, visibleH * CARD)
        val gh = gw / CARD
        return Area(((w - gw) / 2).toInt(), ((h - gh) / 2).toInt(), ((w + gw) / 2).toInt(), ((h + gh) / 2).toInt())
    }

    /** Agranda [a] por cada lado en una fracción de su tamaño. */
    fun grow(a: Area, f: Float): Area {
        val dx = (a.width * f).toInt()
        val dy = (a.height * f).toInt()
        return Area(a.left - dx, a.top - dy, a.right + dx, a.bottom + dy)
    }

    /** Franja de abajo de la carta, donde está el número. */
    fun numberStrip(g: Area): Area =
        Area(g.left - g.width / 10, g.top + (g.height * 0.72f).toInt(), g.right + g.width / 10, g.bottom + g.height / 10)

    /** Pasa una zona de la imagen ya derecha a la del sensor, de [srcW]x[srcH], que hay que girar [rotation] grados a la derecha. */
    fun toSensor(a: Area, rotation: Int, srcW: Int, srcH: Int): Area = when (rotation) {
        90 -> Area(a.top, srcH - a.right, a.bottom, srcH - a.left)
        180 -> Area(srcW - a.right, srcH - a.bottom, srcW - a.left, srcH - a.top)
        270 -> Area(srcW - a.bottom, a.left, srcW - a.top, a.right)
        else -> a
    }
}
