package com.krama.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.krama.core.StepType

/**
 * A single, consistent line-icon language for the app. Step glyphs are drawn with vectors
 * rather than emoji so they look identical on every device, scale cleanly and inherit the
 * sage / terracotta / lavender accent system.
 */
@Composable
fun StepIcon(type: StepType, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension
        val stroke = Stroke(width = unit * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (type) {
            StepType.COUNTDOWN -> drawCountdown(unit, tint, stroke)
            StepType.BELL -> drawBell(unit, tint, stroke)
            StepType.PLAY_AUDIO -> drawNote(unit, tint, stroke)
            StepType.WAIT -> drawLeaf(unit, tint, stroke)
            StepType.REPEAT -> drawLoop(unit, tint, stroke)
            StepType.COUNT_UP -> drawCountUp(unit, tint, stroke)
            StepType.VIBRATION -> drawVibration(unit, tint, stroke)
            StepType.STOP_AUDIO -> drawMuted(unit, tint, stroke)
            StepType.STOP -> drawFlag(unit, tint, stroke)
        }
    }
}

private fun DrawScope.drawCountdown(u: Float, tint: Color, stroke: Stroke) {
    drawCircle(tint, radius = u * 0.30f, center = Offset(u * 0.5f, u * 0.57f), style = stroke)
    drawLine(tint, Offset(u * 0.42f, u * 0.15f), Offset(u * 0.58f, u * 0.15f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(u * 0.5f, u * 0.15f), Offset(u * 0.5f, u * 0.27f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(u * 0.5f, u * 0.57f), Offset(u * 0.5f, u * 0.40f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(u * 0.5f, u * 0.57f), Offset(u * 0.63f, u * 0.57f), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawBell(u: Float, tint: Color, stroke: Stroke) {
    drawCircle(tint, radius = u * 0.05f, center = Offset(u * 0.5f, u * 0.19f))
    val bell = Path().apply {
        moveTo(u * 0.5f, u * 0.24f)
        cubicTo(u * 0.68f, u * 0.24f, u * 0.70f, u * 0.46f, u * 0.70f, u * 0.62f)
        lineTo(u * 0.79f, u * 0.71f)
        lineTo(u * 0.21f, u * 0.71f)
        lineTo(u * 0.30f, u * 0.62f)
        cubicTo(u * 0.30f, u * 0.46f, u * 0.32f, u * 0.24f, u * 0.5f, u * 0.24f)
        close()
    }
    drawPath(bell, tint, style = stroke)
    drawArc(tint, startAngle = 20f, sweepAngle = 140f, useCenter = false,
        topLeft = Offset(u * 0.40f, u * 0.74f), size = Size(u * 0.20f, u * 0.14f), style = stroke)
}

private fun DrawScope.drawNote(u: Float, tint: Color, stroke: Stroke) {
    drawLine(tint, Offset(u * 0.56f, u * 0.26f), Offset(u * 0.56f, u * 0.68f), stroke.width, StrokeCap.Round)
    val flag = Path().apply {
        moveTo(u * 0.56f, u * 0.26f)
        cubicTo(u * 0.72f, u * 0.27f, u * 0.76f, u * 0.34f, u * 0.76f, u * 0.44f)
    }
    drawPath(flag, tint, style = stroke)
    drawOval(tint, topLeft = Offset(u * 0.40f, u * 0.66f), size = Size(u * 0.17f, u * 0.13f))
}

private fun DrawScope.drawLeaf(u: Float, tint: Color, stroke: Stroke) {
    val leaf = Path().apply {
        moveTo(u * 0.27f, u * 0.73f)
        quadraticTo(u * 0.27f, u * 0.30f, u * 0.73f, u * 0.27f)
        quadraticTo(u * 0.73f, u * 0.70f, u * 0.27f, u * 0.73f)
        close()
    }
    drawPath(leaf, tint, style = stroke)
    drawLine(tint, Offset(u * 0.34f, u * 0.66f), Offset(u * 0.64f, u * 0.36f), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawLoop(u: Float, tint: Color, stroke: Stroke) {
    // Two opposing arrows joined by rounded turns — reads as "repeat".
    val top = Path().apply {
        moveTo(u * 0.30f, u * 0.40f)
        lineTo(u * 0.66f, u * 0.40f)
        quadraticTo(u * 0.72f, u * 0.40f, u * 0.72f, u * 0.48f)
    }
    drawPath(top, tint, style = stroke)
    val headTop = Path().apply {
        moveTo(u * 0.56f, u * 0.30f)
        lineTo(u * 0.66f, u * 0.40f)
        lineTo(u * 0.56f, u * 0.50f)
    }
    drawPath(headTop, tint, style = stroke)
    val bottom = Path().apply {
        moveTo(u * 0.70f, u * 0.60f)
        lineTo(u * 0.34f, u * 0.60f)
        quadraticTo(u * 0.28f, u * 0.60f, u * 0.28f, u * 0.52f)
    }
    drawPath(bottom, tint, style = stroke)
    val headBottom = Path().apply {
        moveTo(u * 0.44f, u * 0.50f)
        lineTo(u * 0.34f, u * 0.60f)
        lineTo(u * 0.44f, u * 0.70f)
    }
    drawPath(headBottom, tint, style = stroke)
}

private fun DrawScope.drawCountUp(u: Float, tint: Color, stroke: Stroke) {
    drawCircle(tint, radius = u * 0.31f, center = Offset(u * 0.5f, u * 0.53f), style = stroke)
    drawLine(tint, Offset(u * 0.5f, u * 0.66f), Offset(u * 0.5f, u * 0.40f), stroke.width, StrokeCap.Round)
    val head = Path().apply {
        moveTo(u * 0.39f, u * 0.50f)
        lineTo(u * 0.5f, u * 0.39f)
        lineTo(u * 0.61f, u * 0.50f)
    }
    drawPath(head, tint, style = stroke)
}

private fun DrawScope.drawVibration(u: Float, tint: Color, stroke: Stroke) {
    drawRoundRect(tint, topLeft = Offset(u * 0.41f, u * 0.24f), size = Size(u * 0.18f, u * 0.52f),
        cornerRadius = CornerRadius(u * 0.05f), style = stroke)
    drawArc(tint, startAngle = 110f, sweepAngle = 140f, useCenter = false,
        topLeft = Offset(u * 0.16f, u * 0.34f), size = Size(u * 0.22f, u * 0.32f), style = stroke)
    drawArc(tint, startAngle = -70f, sweepAngle = 140f, useCenter = false,
        topLeft = Offset(u * 0.62f, u * 0.34f), size = Size(u * 0.22f, u * 0.32f), style = stroke)
}

private fun DrawScope.drawMuted(u: Float, tint: Color, stroke: Stroke) {
    val speaker = Path().apply {
        moveTo(u * 0.22f, u * 0.42f)
        lineTo(u * 0.34f, u * 0.42f)
        lineTo(u * 0.48f, u * 0.30f)
        lineTo(u * 0.48f, u * 0.70f)
        lineTo(u * 0.34f, u * 0.58f)
        lineTo(u * 0.22f, u * 0.58f)
        close()
    }
    drawPath(speaker, tint, style = stroke)
    drawLine(tint, Offset(u * 0.62f, u * 0.42f), Offset(u * 0.80f, u * 0.58f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(u * 0.80f, u * 0.42f), Offset(u * 0.62f, u * 0.58f), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawFlag(u: Float, tint: Color, stroke: Stroke) {
    drawLine(tint, Offset(u * 0.34f, u * 0.18f), Offset(u * 0.34f, u * 0.84f), stroke.width, StrokeCap.Round)
    val flag = Path().apply {
        moveTo(u * 0.34f, u * 0.22f)
        lineTo(u * 0.74f, u * 0.22f)
        lineTo(u * 0.74f, u * 0.46f)
        lineTo(u * 0.34f, u * 0.46f)
    }
    drawPath(flag, tint, style = stroke)
}

/** Compact KRAMA mark: three ascending dots joined by a rhythm arc. Used in headers. */
@Composable
fun KramaMark(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val u = size.minDimension
        val r = u * 0.10f
        val c = Offset(u * 0.5f, u * 0.5f)
        drawArc(tint.copy(alpha = 0.35f), startAngle = 160f, sweepAngle = 220f, useCenter = false,
            topLeft = Offset(u * 0.12f, u * 0.12f), size = Size(u * 0.76f, u * 0.76f),
            style = Stroke(width = u * 0.07f, cap = StrokeCap.Round))
        drawCircle(tint, r * 0.8f, Offset(c.x, u * 0.28f))
        drawCircle(tint, r, Offset(u * 0.33f, u * 0.62f))
        drawCircle(tint, r * 1.2f, Offset(u * 0.67f, u * 0.62f))
    }
}
