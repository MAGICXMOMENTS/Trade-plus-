package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val SplashObsidian = Color(0xFF060405)
private val SplashObsidianInner = Color(0xFF090608)
private val SplashCrimson = Color(0xFFDC2626)
private val SplashCrimsonDeep = Color(0xFF991B1B)
private val SplashAmber = Color(0xFFF59E0B)
private val SplashAmberLight = Color(0xFFFBBF24)
private val SplashGoldPale = Color(0xFFFDE68A)
private val SplashEmerald = Color(0xFF10B981)
private val SplashSlateLight = Color(0xFFE2E8F0)
private val SplashSlateMuted = Color(0xFF94A3B8)

private data class SparkSpec(
    val xFraction: Float,
    val startYFraction: Float,
    val sizeDp: Float,
    val phaseOffset: Float
)

private val SplashSparks = listOf(
    SparkSpec(0.14f, 0.78f, 3.5f, 0.05f),
    SparkSpec(0.24f, 0.84f, 2.5f, 0.22f),
    SparkSpec(0.36f, 0.72f, 4.0f, 0.41f),
    SparkSpec(0.49f, 0.86f, 3.0f, 0.63f),
    SparkSpec(0.62f, 0.75f, 3.5f, 0.18f),
    SparkSpec(0.73f, 0.82f, 2.5f, 0.52f),
    SparkSpec(0.84f, 0.76f, 4.0f, 0.77f),
    SparkSpec(0.30f, 0.68f, 2.8f, 0.89f),
    SparkSpec(0.68f, 0.66f, 3.2f, 0.34f),
    SparkSpec(0.54f, 0.70f, 2.5f, 0.94f)
)

@Composable
fun TradeWingSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val emblemAlpha = remember { Animatable(0f) }
    val emblemScale = remember { Animatable(0.85f) }
    val wingProgress = remember { Animatable(0f) }
    val strikeProgress = remember { Animatable(0f) }
    val chartProgress = remember { Animatable(0f) }
    val progressAnim = remember { Animatable(0f) }

    var showTradeWord by remember { mutableStateOf(false) }
    var showWingsTagline by remember { mutableStateOf(false) }
    var showReadyBadge by remember { mutableStateOf(false) }
    var progressPct by remember { mutableIntStateOf(0) }

    val statusText = remember(progressPct) {
        when {
            progressPct >= 100 -> "Ready to trade."
            progressPct >= 82 -> "Connecting live order books..."
            progressPct >= 55 -> "Unfurling trading wings..."
            progressPct >= 28 -> "Swapping tea for alpha..."
            else -> "Brewing market feed..."
        }
    }

    LaunchedEffect(Unit) {
        // Entrance & background chart line draw
        launch {
            emblemAlpha.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
        }
        launch {
            emblemScale.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
        }
        launch {
            chartProgress.animateTo(1f, tween(2400, easing = FastOutSlowInEasing))
        }
        // Progress bar 0 -> 100 over ~2.6s while driving status text & percentage
        launch {
            progressAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2550, easing = LinearEasing)
            ) {
                progressPct = (value * 100f).roundToInt().coerceIn(0, 100)
            }
        }
        // Step A (280ms): Unfurl gold-trimmed white wings behind 'T'
        launch {
            delay(280)
            wingProgress.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
        }
        // Step B (880ms): Strike through "Tea"
        launch {
            delay(880)
            strikeProgress.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        }
        // Step C (1380ms): Morph "Tea" -> "Trade"
        launch {
            delay(1380)
            showTradeWord = true
        }
        // Step D (1780ms): Reveal "T gives you wings"
        launch {
            delay(1780)
            showWingsTagline = true
        }
        // Wait for progress completion + brief ready reveal, then enter app automatically
        delay(2600)
        showReadyBadge = true
        delay(480)
        onFinished()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "splash_ambient")
    val wingHoverOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wing_hover"
    )
    val pulseRing1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring_1"
    )
    val pulseRing2 by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring_2"
    )
    val sparkClock by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spark_clock"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SplashObsidian)
            .testTag("trade_wing_splash_screen")
    ) {
        val compactHeight = maxHeight < 640.dp

        // Background Grid, Ambient Crimson/Gold Glow, Sparks, & Animated Trading Line
        Canvas(modifier = Modifier.fillMaxSize()) {
            // 1. Subtle fintech grid (36dp)
            val stepPx = 36.dp.toPx()
            var x = 0f
            while (x <= size.width) {
                drawLine(
                    color = Color(0xFFE11D48).copy(alpha = 0.06f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx()
                )
                x += stepPx
            }
            var y = 0f
            while (y <= size.height) {
                drawLine(
                    color = SplashAmber.copy(alpha = 0.045f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
                y += stepPx
            }

            // 2. Radial crimson & gold ambient glow
            val glowCenter = Offset(size.width * 0.5f, size.height * 0.43f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFDC141E).copy(alpha = 0.24f),
                        SplashAmber.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = glowCenter,
                    radius = size.minDimension * 0.68f
                ),
                radius = size.minDimension * 0.68f,
                center = glowCenter
            )

            // 3. Rising golden sparks
            SplashSparks.forEach { spec ->
                val t = (sparkClock + spec.phaseOffset) % 1f
                val alpha = when {
                    t < 0.25f -> (t / 0.25f) * 0.85f
                    else -> ((1f - t) / 0.75f) * 0.85f
                }.coerceIn(0f, 1f)
                val sx = size.width * spec.xFraction
                val sy = size.height * spec.startYFraction - t * 110.dp.toPx()
                val radiusPx = spec.sizeDp.dp.toPx() * (0.7f + 0.5f * t)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            SplashGoldPale.copy(alpha = alpha),
                            SplashAmber.copy(alpha = alpha * 0.7f),
                            Color.Transparent
                        ),
                        center = Offset(sx, sy),
                        radius = radiusPx * 2.2f
                    ),
                    radius = radiusPx * 2.2f,
                    center = Offset(sx, sy)
                )
            }

            // 4. Faint animated rising trading chart silhouette near lower quarter
            val chartTop = size.height * 0.64f
            val chartBottom = size.height * 0.87f
            val chartH = chartBottom - chartTop
            val pts = listOf(
                0f to 0.82f,
                0.11f to 0.74f,
                0.21f to 0.78f,
                0.33f to 0.56f,
                0.44f to 0.63f,
                0.56f to 0.40f,
                0.68f to 0.47f,
                0.80f to 0.22f,
                0.91f to 0.28f,
                1.00f to 0.10f
            ).map { (fx, fy) ->
                Offset(fx * size.width, chartTop + fy * chartH)
            }
            val linePath = Path().apply {
                pts.forEachIndexed { idx, p ->
                    if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                }
            }
            val fillPath = Path().apply {
                pts.forEachIndexed { idx, p ->
                    if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                }
                lineTo(size.width, chartBottom)
                lineTo(0f, chartBottom)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        SplashCrimson.copy(alpha = 0.14f * chartProgress.value),
                        Color.Transparent
                    ),
                    startY = chartTop,
                    endY = chartBottom
                )
            )
            val measured = PathMeasure().apply { setPath(linePath, false) }
            val drawnPath = Path()
            measured.getSegment(0f, measured.length * chartProgress.value, drawnPath, true)
            drawPath(
                path = drawnPath,
                color = SplashAmber.copy(alpha = 0.26f),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Subtle floating background market ticker watermarks
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 22.dp)
        ) {
            Text(
                text = "NIFTY +1.84% ▲",
                color = SplashAmberLight.copy(alpha = 0.26f),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(top = 18.dp)
            )
            Text(
                text = "ALPHA +3.12%",
                color = SplashCrimson.copy(alpha = 0.34f),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 42.dp)
            )
            if (!compactHeight) {
                Text(
                    text = "BULLISH ↗",
                    color = SplashEmerald.copy(alpha = 0.28f),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 128.dp)
                )
                Text(
                    text = "EXEC 12ms",
                    color = SplashGoldPale.copy(alpha = 0.24f),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 148.dp)
                )
            }
        }

        // Main Foreground Content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Ready Toast (appears cleanly at 100%)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = showReadyBadge,
                    enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { -12 },
                    exit = fadeOut(tween(200))
                ) {
                    Surface(
                        color = SplashAmber.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, SplashAmberLight.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(SplashAmberLight)
                            )
                            Text(
                                text = "Markets Live • Ready to Fly",
                                color = SplashGoldPale,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // Center Brand Hero: Wordplay + Winged 'T' Vector + Tagline
            Column(
                modifier = Modifier.widthIn(max = 440.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Top Wordplay Headline: "Have a [Tea -> Trade]"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Have a ",
                        color = SplashSlateLight,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compactHeight) 24.sp else 28.sp
                    )
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.height(38.dp)
                    ) {
                        if (!showTradeWord) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Tea",
                                    color = SplashAmberLight,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (compactHeight) 24.sp else 28.sp
                                )
                                Canvas(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .padding(horizontal = 0.dp)
                                ) {
                                    val w = size.width * 1.12f * strikeProgress.value
                                    val startX = -size.width * 0.06f
                                    val cy = size.height * 0.54f
                                    if (w > 0f) {
                                        drawLine(
                                            color = Color(0xFFEF4444),
                                            start = Offset(startX, cy),
                                            end = Offset(startX + w, cy),
                                            strokeWidth = 3.2.dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }
                            }
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showTradeWord,
                            enter = fadeIn(tween(340)) + scaleIn(
                                animationSpec = tween(380, easing = FastOutSlowInEasing),
                                initialScale = 0.88f
                            )
                        ) {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    ) {
                                        append("T")
                                    }
                                    withStyle(
                                        SpanStyle(
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    SplashGoldPale,
                                                    SplashAmber,
                                                    Color(0xFFFCD34D)
                                                )
                                            ),
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    ) {
                                        append("rade")
                                    }
                                },
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = if (compactHeight) 25.sp else 29.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (compactHeight) 14.dp else 22.dp))

                // Hero Winged 'T' Emblem with Concentric Pulse Rings
                val emblemSize = if (compactHeight) 184.dp else 220.dp
                Box(
                    modifier = Modifier.size(emblemSize),
                    contentAlignment = Alignment.Center
                ) {
                    // Pulse Ring 1
                    val r1Scale = 0.72f + pulseRing1 * 0.42f
                    val r1Alpha = (1f - pulseRing1) * 0.35f
                    Box(
                        modifier = Modifier
                            .size(emblemSize * 0.74f)
                            .graphicsLayer {
                                scaleX = r1Scale
                                scaleY = r1Scale
                                alpha = r1Alpha
                            }
                            .border(1.2.dp, Color(0xFFEF4444), RoundedCornerShape(36.dp))
                    )
                    // Pulse Ring 2
                    val p2 = pulseRing2 % 1f
                    val r2Scale = 0.76f + p2 * 0.44f
                    val r2Alpha = (1f - p2) * 0.22f
                    Box(
                        modifier = Modifier
                            .size(emblemSize * 0.86f)
                            .graphicsLayer {
                                scaleX = r2Scale
                                scaleY = r2Scale
                                alpha = r2Alpha
                            }
                            .border(1.dp, SplashAmberLight, RoundedCornerShape(42.dp))
                    )

                    // Vector Winged 'T' Emblem Canvas
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(emblemSize * 0.87f)
                            .graphicsLayer {
                                alpha = emblemAlpha.value
                                scaleX = emblemScale.value
                                scaleY = emblemScale.value
                                translationY = wingHoverOffset.dp.toPx()
                            }
                    ) {
                        drawWingedTEmblem(wingProgress = wingProgress.value)
                    }
                }

                Spacer(modifier = Modifier.height(if (compactHeight) 12.dp else 18.dp))

                // Lower Tagline: "[T] gives you wings" + "TRADE WING • ELEVATE EVERY TRADE"
                Box(
                    modifier = Modifier.height(64.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showWingsTagline,
                        enter = fadeIn(tween(420)) + slideInVertically(tween(420)) { 18 }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(SplashCrimson, SplashCrimsonDeep)
                                            )
                                        )
                                        .border(
                                            1.dp,
                                            SplashAmberLight.copy(alpha = 0.6f),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(horizontal = 9.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "T",
                                        color = Color.White,
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Black,
                                        fontSize = if (compactHeight) 19.sp else 22.sp
                                    )
                                }
                                Text(
                                    text = "gives you wings",
                                    style = TextStyle(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.White,
                                                Color(0xFFFEF3C7),
                                                Color(0xFFFCD34D)
                                            )
                                        ),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = if (compactHeight) 22.sp else 25.sp
                                    )
                                )
                            }
                            Text(
                                text = "TRADE WING  •  ELEVATE EVERY TRADE",
                                color = SplashAmberLight.copy(alpha = 0.8f),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                                letterSpacing = 2.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Bottom Loading Progress & Security Caption
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusText,
                        color = SplashSlateLight.copy(alpha = 0.9f),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "$progressPct%",
                        color = SplashAmberLight,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                // Progress Track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF262626))
                        .border(0.75.dp, Color(0xFF404040).copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                        .padding(1.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressAnim.value.coerceIn(0f, 1f))
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(SplashCrimson, SplashAmber, SplashGoldPale)
                                )
                            )
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = SplashAmberLight,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "INSTITUTIONAL-GRADE EXECUTION",
                        color = SplashSlateMuted,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawWingedTEmblem(wingProgress: Float) {
    val sx = size.width / 300f
    val sy = size.height / 260f

    fun px(x: Float) = x * sx
    fun py(y: Float) = y * sy

    val goldBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFFFF3B0),
            Color(0xFFF59E0B),
            Color(0xFFFDE68A),
            Color(0xFFB45309),
            Color(0xFFFBBF24)
        ),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )
    val featherBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFFFFF),
            Color(0xFFF1F5F9),
            Color(0xFFCBD5E1)
        )
    )
    val bevelLightBrush = Brush.linearGradient(
        colors = listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC))
    )
    val bevelShadowBrush = Brush.linearGradient(
        colors = listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8))
    )

    val wAlpha = (wingProgress * 1.25f).coerceIn(0f, 1f)
    val t = wingProgress.coerceIn(0f, 1f)
    val wingScale = 0.82f + 0.18f * t
    val leftTx = (1f - t) * 18f * sx
    val rightTx = -(1f - t) * 18f * sx
    val leftRot = (1f - t) * 14f
    val rightRot = -(1f - t) * 14f

    // 1. Left Wing (4 layered feathers)
    if (wAlpha > 0.01f) {
        withTransform({
            translate(left = leftTx)
            rotate(degrees = leftRot, pivot = Offset(px(120f), py(105f)))
            scale(scaleX = wingScale, scaleY = wingScale, pivot = Offset(px(120f), py(105f)))
        }) {
            val lf4 = Path().apply {
                moveTo(px(126f), py(122f))
                cubicTo(px(106f), py(124f), px(92f), py(135f), px(82f), py(146f))
                cubicTo(px(96f), py(146f), px(112f), py(138f), px(126f), py(130f))
                close()
            }
            val lf3 = Path().apply {
                moveTo(px(104f), py(114f))
                cubicTo(px(80f), py(116f), px(62f), py(126f), px(48f), py(136f))
                cubicTo(px(68f), py(137f), px(88f), py(131f), px(108f), py(122f))
                close()
            }
            val lf2 = Path().apply {
                moveTo(px(96f), py(98f))
                cubicTo(px(66f), py(96f), px(42f), py(104f), px(24f), py(112f))
                cubicTo(px(48f), py(117f), px(74f), py(115f), px(98f), py(107f))
                close()
            }
            val lf1 = Path().apply {
                moveTo(px(134f), py(86f))
                cubicTo(px(112f), py(64f), px(64f), py(56f), px(16f), py(32f))
                cubicTo(px(24f), py(64f), px(52f), py(84f), px(96f), py(92f))
                lineTo(px(96f), py(86f))
                close()
            }
            listOf(
                lf4 to 3.2f,
                lf3 to 3.4f,
                lf2 to 3.6f,
                lf1 to 4.0f
            ).forEach { (p, strokeW) ->
                drawPath(path = p, brush = featherBrush, alpha = wAlpha)
                drawPath(
                    path = p,
                    brush = goldBrush,
                    alpha = wAlpha,
                    style = Stroke(width = strokeW * sx, join = StrokeJoin.Round)
                )
            }
        }

        // 2. Right Wing (symmetrical 4 layered feathers)
        withTransform({
            translate(left = rightTx)
            rotate(degrees = rightRot, pivot = Offset(px(180f), py(105f)))
            scale(scaleX = wingScale, scaleY = wingScale, pivot = Offset(px(180f), py(105f)))
        }) {
            val rf4 = Path().apply {
                moveTo(px(174f), py(122f))
                cubicTo(px(194f), py(124f), px(208f), py(135f), px(218f), py(146f))
                cubicTo(px(204f), py(146f), px(188f), py(138f), px(174f), py(130f))
                close()
            }
            val rf3 = Path().apply {
                moveTo(px(196f), py(114f))
                cubicTo(px(220f), py(116f), px(238f), py(126f), px(252f), py(136f))
                cubicTo(px(232f), py(137f), px(212f), py(131f), px(192f), py(122f))
                close()
            }
            val rf2 = Path().apply {
                moveTo(px(204f), py(98f))
                cubicTo(px(234f), py(96f), px(258f), py(104f), px(276f), py(112f))
                cubicTo(px(252f), py(117f), px(226f), py(115f), px(202f), py(107f))
                close()
            }
            val rf1 = Path().apply {
                moveTo(px(166f), py(86f))
                cubicTo(px(188f), py(64f), px(236f), py(56f), px(284f), py(32f))
                cubicTo(px(276f), py(64f), px(248f), py(84f), px(204f), py(92f))
                lineTo(px(204f), py(86f))
                close()
            }
            listOf(
                rf4 to 3.2f,
                rf3 to 3.4f,
                rf2 to 3.6f,
                rf1 to 4.0f
            ).forEach { (p, strokeW) ->
                drawPath(path = p, brush = featherBrush, alpha = wAlpha)
                drawPath(
                    path = p,
                    brush = goldBrush,
                    alpha = wAlpha,
                    style = Stroke(width = strokeW * sx, join = StrokeJoin.Round)
                )
            }
        }
    }

    // 3. Obsidian Cutout Gap around the 'T' so it pops cleanly over the wings
    val tCutout = Path().apply {
        moveTo(px(90f), py(82f))
        lineTo(px(138f), py(82f))
        lineTo(px(150f), py(94f))
        lineTo(px(162f), py(82f))
        lineTo(px(210f), py(82f))
        lineTo(px(210f), py(124f))
        lineTo(px(172f), py(124f))
        lineTo(px(172f), py(226f))
        lineTo(px(128f), py(226f))
        lineTo(px(128f), py(124f))
        lineTo(px(90f), py(124f))
        close()
    }
    drawPath(path = tCutout, color = SplashObsidianInner)

    // 4. Main White 3D Beveled 'T' Body
    val tBody = Path().apply {
        moveTo(px(96f), py(88f))
        lineTo(px(139f), py(88f))
        lineTo(px(150f), py(99f))
        lineTo(px(161f), py(88f))
        lineTo(px(204f), py(88f))
        lineTo(px(204f), py(118f))
        lineTo(px(165f), py(118f))
        lineTo(px(165f), py(220f))
        lineTo(px(135f), py(220f))
        lineTo(px(135f), py(118f))
        lineTo(px(96f), py(118f))
        close()
    }
    drawPath(path = tBody, brush = bevelLightBrush)

    fun poly(vararg coords: Pair<Float, Float>): Path = Path().apply {
        coords.forEachIndexed { i, (x, y) ->
            if (i == 0) moveTo(px(x), py(y)) else lineTo(px(x), py(y))
        }
        close()
    }

    // Bevel Top & Left Highlights
    drawPath(poly(96f to 88f, 139f to 88f, 136f to 93f, 101f to 93f), color = Color.White)
    drawPath(poly(161f to 88f, 204f to 88f, 199f to 93f, 164f to 93f), color = Color.White)
    drawPath(poly(96f to 88f, 101f to 93f, 101f to 113f, 96f to 118f), color = Color(0xFFF8FAFC))
    drawPath(poly(135f to 113f, 140f to 118f, 140f to 215f, 135f to 220f), color = Color(0xFFF1F5F9))

    // Bevel Bottom & Right Shaded Facets
    drawPath(poly(96f to 118f, 101f to 113f, 140f to 113f, 135f to 118f), brush = bevelShadowBrush)
    drawPath(poly(160f to 113f, 199f to 113f, 204f to 118f, 165f to 118f), brush = bevelShadowBrush)
    drawPath(poly(204f to 88f, 199f to 93f, 199f to 113f, 204f to 118f), color = Color(0xFFCBD5E1))
    drawPath(poly(165f to 118f, 160f to 113f, 160f to 215f, 165f to 220f), brush = bevelShadowBrush)
    drawPath(poly(135f to 220f, 140f to 215f, 160f to 215f, 165f to 220f), color = Color(0xFF94A3B8))

    // Signature Metallic Gold V-Dip Trim at Top Center of 'T'
    val vDip = Path().apply {
        moveTo(px(137f), py(88f))
        lineTo(px(150f), py(101f))
        lineTo(px(163f), py(88f))
    }
    drawPath(
        path = vDip,
        brush = goldBrush,
        style = Stroke(width = 3.5f * sx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}
