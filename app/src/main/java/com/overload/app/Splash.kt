package com.overload.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin

/**
 * The web app's one-time "welcome splash" on open (2.0): a rotating plate, two animated squiggly
 * lines, a cosmetic particle effect (classic/lightning/forge/galaxy, from Customize), the OVERLOAD
 * wordmark and a greeting + today's workout/streak line. Auto-dismisses, or tap to skip.
 */
@Composable
fun WelcomeSplash(vm: OverloadViewModel, d: AppData, c: Ctx, onDone: () -> Unit) {
    val day = d.plan?.getOrNull(dayIdx(today())) ?: run { onDone(); return }
    val hr = java.time.LocalTime.now().hour
    val greet = if (hr < 12) "Good morning" else if (hr < 18) "Good afternoon" else "Good evening"
    val week = weekAgg(d, weekDates(today()))
    val streak = c.eng.streak
    val extra = if (week.prs > 0) " · ${week.prs} PR${if (week.prs > 1) "s" else ""} this week" else if (streak > 1) " · $streak week streak" else ""
    val line = if (day.type == "off") "Rest day. You earned it.$extra" else "${day.name} today$extra"
    val er = c.eng.rank
    val neon = er >= 5
    val gold = er >= 7
    val fx = c.look("welcome")

    val scope = rememberCoroutineScope()
    val alpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }
    var dismissed by remember { mutableStateOf(false) }
    fun dismiss() { if (dismissed) return; dismissed = true; scope.launch {
        launch { alpha.animateTo(0f, tween(350)) }; exitScale.animateTo(1.04f, tween(350)); onDone()
    } }
    LaunchedEffect(Unit) { delay(1250); dismiss() }

    val plateIn = remember { Animatable(0f) }
    val ringIn = remember { Animatable(0f) }
    val wmIn = remember { Animatable(0f) }
    val subIn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { plateIn.animateTo(1f, tween(750, easing = CubicBezierEasing(.2f, .9f, .25f, 1f))) }
        delay(250); launch { ringIn.animateTo(1f, tween(900)) }
        delay(100); launch { wmIn.animateTo(1f, tween(500)) }
        delay(150); subIn.animateTo(1f, tween(500))
    }

    Box(
        Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value; scaleX = exitScale.value; scaleY = exitScale.value }
            .background(ov.bg).clickable { dismiss() },
        contentAlignment = Alignment.Center
    ) {
        SplashGlow()
        SplashLines(neon)
        if (fx == "lightning") LightningFx()
        if (fx == "forge") ForgeFx()
        if (fx == "galaxy") GalaxyFx()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(170.dp).graphicsLayer { this.alpha = ringIn.value * .9f; val s = .92f + ringIn.value * .08f; scaleX = s; scaleY = s }
                        .background(Brush.radialGradient(listOf((if (neon) Blue else Blue).copy(.55f), Color.Transparent)), androidx.compose.foundation.shape.CircleShape)
                        .blur(18.dp)
                )
                Plate(
                    if (gold) "gold" else "black", if (gold) "done" else "idle", label = "OVERLOAD",
                    modifier = Modifier.size(150.dp).graphicsLayer {
                        val s = .4f + plateIn.value * .6f; scaleX = s; scaleY = s; rotationZ = (1f - plateIn.value) * -60f
                    }
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.graphicsLayer { this.alpha = wmIn.value; translationY = (1f - wmIn.value) * 14f }) {
                OvText("OVER", 40, FontWeight.Black, ov.ink)
                androidx.compose.material3.Text(
                    "LOAD", style = TextStyle(brush = Brush.horizontalGradient(listOf(Color(0xFFFF3D4A), Color(0xFFFF7A3D))),
                        fontSize = 40.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic)
                )
            }
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.graphicsLayer { this.alpha = subIn.value; translationY = (1f - subIn.value) * 14f },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (d.settings.name.isNotEmpty()) OvText("$greet, ${d.settings.name}", 15, FontWeight.Bold, ov.mute, align = TextAlign.Center)
                OvText(line, 15, FontWeight.Bold, ov.mute, align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun SplashGlow() {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.TopCenter).offset(y = (-40).dp).size(340.dp).background(Red.copy(.28f), androidx.compose.foundation.shape.CircleShape).blur(70.dp))
        Box(Modifier.align(Alignment.BottomStart).offset(x = (-60).dp, y = 60.dp).size(300.dp).background(Blue.copy(.22f), androidx.compose.foundation.shape.CircleShape).blur(70.dp))
        Box(Modifier.align(Alignment.TopEnd).offset(x = 60.dp, y = (-60).dp).size(300.dp).background(Color(0xFFFFBE0B).copy(.2f), androidx.compose.foundation.shape.CircleShape).blur(70.dp))
    }
}

/** The two animated squiggly lines across the top/bottom of the splash, drawn on like the web's stroke-dashoffset animation. */
@Composable
private fun SplashLines(neon: Boolean) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(100); progress.animateTo(1f, tween(1100)) }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        listOf(.22f to (.06f to Red), .78f to (.08f to Blue)).forEachIndexed { i, (y, av) ->
            val (amp, color) = av
            val n = 60; val upto = (n * progress.value).toInt().coerceIn(0, n)
            if (upto < 1) return@forEachIndexed
            val path = androidx.compose.ui.graphics.Path()
            for (k in 0..upto) {
                val t = k / n.toFloat()
                val x = (-5f + 110f * t) / 100f * w
                val yy = (y * 100f + amp * 100f * sin(t * 6.28f + i * 2f)) / 100f * h
                if (k == 0) path.moveTo(x, yy) else path.lineTo(x, yy)
            }
            drawPath(path, color, alpha = if (neon) .95f else .6f, style = Stroke(width = if (neon) 2.2f else 1.1f, cap = StrokeCap.Round))
        }
    }
}

private const val LIGHTNING_BOLT = "M62 0L44 40h12L40 100l30-56H58l14-44z"

@Composable
private fun LightningFx() {
    val a by rememberInfiniteTransition(label = "lf").animateFloat(0f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "la")
    val path = remember { addPathNodes(LIGHTNING_BOLT).toPath() }
    Canvas(Modifier.fillMaxSize()) {
        val s = minOf(size.width, size.height) / 100f
        scale(s, s, pivot = Offset.Zero) { drawPath(path, Color(0xFFFFF6C8), alpha = a * .8f) }
    }
}

@Composable
private fun ForgeFx() {
    val t by rememberInfiniteTransition(label = "fg").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "ft")
    Canvas(Modifier.fillMaxSize()) {
        repeat(24) { i ->
            val delay = (i % 8) * .15f / 1.4f
            val p = ((t - delay) % 1f + 1f) % 1f
            val x = ((i * 37) % 100) / 100f * size.width
            val y = size.height * (1f - p * .8f)
            drawCircle(Color(0xFFFFB347), 2.5f, Offset(x, y), alpha = (1f - p).coerceIn(0f, 1f))
        }
    }
}

@Composable
private fun GalaxyFx() {
    val t by rememberInfiniteTransition(label = "gx").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "gt")
    Canvas(Modifier.fillMaxSize()) {
        repeat(40) { i ->
            val delay = (i % 7) * .2f / 1.4f
            val p = ((t - delay) % 1f + 1f) % 1f
            val tw = (sin(p * 6.28f) * .5f + .5f)
            val x = ((i * 53) % 100) / 100f * size.width
            val y = ((i * 29) % 100) / 100f * size.height
            drawCircle(Color.White, 1.3f, Offset(x, y), alpha = tw)
        }
    }
}
