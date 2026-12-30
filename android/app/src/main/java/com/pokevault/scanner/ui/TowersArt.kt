package com.pokevault.scanner.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate

/*
 * Las torres de Guerra de Torres. Son dibujos propios hechos con formas: tienen cara, y cuanta menos vida
 * les queda más grietas y más susto.
 */

private fun DrawScope.shape(p: Path, fill: Brush, line: Float) {
    drawPath(p, Outline, style = Stroke(line * 2, join = StrokeJoin.Round))
    drawPath(p, fill)
}

/** Ocupa todo el lienzo. [life] va de 0 a 1, [t] son segundos para que la bandera y los ojos se muevan. */
internal fun DrawScope.drawTower(color: Color, life: Float, t: Float) {
    val w = size.width
    val h = size.height
    val line = w * .035f
    fun x(v: Float) = v * w
    fun y(v: Float) = v * h
    drawOval(Color(0x332B0F55), Offset(x(.08f), y(.9f)), Size(x(.84f), y(.1f)))
    if (life <= 0f) return drawRubble(color, line)

    // Bandera
    drawLine(Outline, Offset(x(.5f), y(.03f)), Offset(x(.5f), y(.3f)), line * 1.4f, StrokeCap.Round)
    val wave = kotlin.math.sin(t * 5f) * h * .015f
    shape(Path().apply {
        moveTo(x(.52f), y(.04f))
        quadraticTo(x(.64f), y(.02f) + wave, x(.8f), y(.08f) - wave)
        lineTo(x(.72f), y(.12f))
        lineTo(x(.8f), y(.18f) - wave)
        quadraticTo(x(.64f), y(.13f) + wave, x(.52f), y(.17f))
        close()
    }, Brush.verticalGradient(listOf(Yellow, Orange)), line * .7f)

    val wall = Brush.horizontalGradient(listOf(color.lighter(.3f), color, color.darker(.25f)))
    shape(Path().apply {
        moveTo(x(.24f), y(.42f)); lineTo(x(.76f), y(.42f)); lineTo(x(.82f), y(.94f)); lineTo(x(.18f), y(.94f)); close()
    }, wall, line)
    shape(Path().apply {
        moveTo(x(.12f), y(.24f)); lineTo(x(.28f), y(.24f)); lineTo(x(.28f), y(.31f)); lineTo(x(.42f), y(.31f)); lineTo(x(.42f), y(.24f))
        lineTo(x(.58f), y(.24f)); lineTo(x(.58f), y(.31f)); lineTo(x(.72f), y(.31f)); lineTo(x(.72f), y(.24f)); lineTo(x(.88f), y(.24f))
        lineTo(x(.85f), y(.47f)); lineTo(x(.15f), y(.47f)); close()
    }, Brush.verticalGradient(listOf(color.lighter(.55f), color)), line)

    // Puerta que hace de boca
    val scared = life < .4f
    val mouth = if (scared) .15f else .11f
    drawRoundRect(Outline, Offset(x(.5f - mouth) - line, y(.75f) - line), Size(x(mouth * 2) + line * 2, y(.19f) + line), CornerRadius(x(.13f)))
    drawRoundRect(Brush.verticalGradient(listOf(Yellow, Orange)), Offset(x(.5f - mouth), y(.75f)), Size(x(mouth * 2), y(.18f)), CornerRadius(x(.11f)))
    // Ojos
    val blink = if (t % 3.7f < .12f) .15f else 1f
    for (side in listOf(-1f, 1f)) {
        val c = Offset(x(.5f + side * .14f), y(.61f))
        val r = x(if (scared) .1f else .085f)
        drawOval(Outline, Offset(c.x - r - line * .6f, c.y - (r * 1.15f) * blink - line * .6f), Size(r * 2 + line * 1.2f, r * 2.3f * blink + line * 1.2f))
        drawOval(Color.White, Offset(c.x - r, c.y - r * 1.15f * blink), Size(r * 2, r * 2.3f * blink))
        if (blink == 1f) drawCircle(Outline, r * if (scared) .4f else .55f, Offset(c.x + r * .2f * kotlin.math.sin(t * .9f), c.y + r * .1f))
    }
    // Grietas
    if (life < .75f) crack(listOf(.22f to .7f, .3f to .75f, .25f to .82f, .33f to .9f), line)
    if (life < .5f) crack(listOf(.8f to .72f, .7f to .77f, .76f to .84f, .69f to .92f), line)
    if (life < .3f) crack(listOf(.2f to .28f, .28f to .36f, .23f to .44f), line)
}

private fun DrawScope.crack(points: List<Pair<Float, Float>>, line: Float) = drawPath(Path().apply {
    points.forEachIndexed { i, (a, b) -> if (i == 0) moveTo(a * size.width, b * size.height) else lineTo(a * size.width, b * size.height) }
}, Outline, style = Stroke(line * .8f, cap = StrokeCap.Round, join = StrokeJoin.Round))

private fun DrawScope.drawRubble(color: Color, line: Float) {
    listOf(Triple(.26f, .84f, .17f), Triple(.74f, .85f, .15f), Triple(.5f, .78f, .2f), Triple(.4f, .9f, .12f), Triple(.62f, .91f, .11f)).forEachIndexed { i, (a, b, r) ->
        val c = Offset(a * size.width, b * size.height)
        val s = r * size.width
        rotate(i * 37f, c) {
            drawRoundRect(Outline, Offset(c.x - s - line, c.y - s * .8f - line), Size(s * 2 + line * 2, s * 1.6f + line * 2), CornerRadius(s * .4f))
            drawRoundRect(Brush.verticalGradient(listOf(color.lighter(.2f), color.darker(.2f))), Offset(c.x - s, c.y - s * .8f), Size(s * 2, s * 1.6f), CornerRadius(s * .3f))
        }
    }
}
