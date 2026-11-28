package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BearRedBright
import com.example.ui.theme.BullGreenBright
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldBright
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val scale = remember { Animatable(0.84f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, animationSpec = tween(600, easing = FastOutSlowInEasing))
        alpha.animateTo(1f, animationSpec = tween(500))
        delay(1200)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF062320), EmeraldDeep, EmeraldPrimary)
                )
            )
            .clickable { onFinished() }
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .scale(scale.value)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF072622))
                    .border(2.5.dp, GoldBright, RoundedCornerShape(28.dp))
                    .padding(18.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    drawRoundRect(
                        color = BullGreenBright,
                        topLeft = Offset(w * 0.10f, h * 0.48f),
                        size = Size(w * 0.18f, h * 0.36f),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawRoundRect(
                        color = BearRedBright,
                        topLeft = Offset(w * 0.41f, h * 0.35f),
                        size = Size(w * 0.18f, h * 0.40f),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawRoundRect(
                        color = BullGreenBright,
                        topLeft = Offset(w * 0.72f, h * 0.20f),
                        size = Size(w * 0.18f, h * 0.48f),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )

                    val arrowPath = Path().apply {
                        moveTo(w * 0.08f, h * 0.80f)
                        lineTo(w * 0.45f, h * 0.52f)
                        lineTo(w * 0.62f, h * 0.58f)
                        lineTo(w * 0.90f, h * 0.14f)
                    }
                    drawPath(
                        path = arrowPath,
                        color = GoldBright,
                        style = Stroke(
                            width = 5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    val head = Path().apply {
                        moveTo(w * 0.95f, h * 0.08f)
                        lineTo(w * 0.76f, h * 0.15f)
                        lineTo(w * 0.89f, h * 0.28f)
                        close()
                    }
                    drawPath(path = head, color = GoldBright)
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "BASIC TRADER",
                style = MaterialTheme.typography.displaySmall.copy(
                    color = Color.White,
                    letterSpacing = 1.8.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.launched_by).uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    color = Color(0xFF99F6E4),
                    letterSpacing = 2.2.sp
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.tagline_splash),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = GoldBright,
                    letterSpacing = 1.sp
                ),
                modifier = Modifier.alpha(alpha.value.coerceAtLeast(0.4f))
            )
            Spacer(modifier = Modifier.height(28.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                strokeWidth = 2.5.dp,
                color = GoldBright
            )
        }
    }
}
