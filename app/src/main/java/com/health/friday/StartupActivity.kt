package com.health.friday

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.health.friday.settings.SettingsRepository
import com.health.friday.ui.components.fridayGlassBackdrop
import com.health.friday.ui.theme.FRIDAYTheme
import com.health.friday.ui.theme.FridayBlue
import com.health.friday.ui.theme.FridayCardLight
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridaySky
import com.health.friday.ui.theme.FridayText
import kotlinx.coroutines.delay

class StartupActivity : ComponentActivity() {

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(savedInstanceState)
        val isDark = SettingsRepository(this).isDarkModeEnabled()
        enableEdgeToEdge(
            statusBarStyle = if (isDark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            },
            navigationBarStyle = if (isDark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            }
        )

        setContent {
            FRIDAYTheme(
                darkTheme = isDark,
                dynamicColor = false
            ) {
                StartupContent(
                    onFinished = {
                        openMainActivity()
                    }
                )
            }
        }
    }

    private fun openMainActivity() {

        startActivity(
            Intent(
                this,
                MainActivity::class.java
            )
        )

        finish()
    }
}

@Composable
private fun StartupContent(
    onFinished: () -> Unit
) {

    var visible by remember {
        mutableStateOf(true)
    }

    LaunchedEffect(Unit) {

        delay(650L)

        visible = false

        delay(180L)

        onFinished()
    }

    StartupScreen(
        visible = visible
    )
}

@Composable
private fun StartupScreen(
    visible: Boolean
) {

    val fade by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "startup_fade"
    )

    val infiniteTransition =
        rememberInfiniteTransition(
            label = "startup_orb"
        )

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 900,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .fridayGlassBackdrop()
            .alpha(fade),
        contentAlignment = Alignment.Center
    ) {

        val skyColor = FridaySky
        val royalBlueColor = FridayRoyalBlue
        val blueColor = FridayBlue
        val pureWhiteColor = FridayPureWhite

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Canvas(
                modifier = Modifier.size(116.dp)
            ) {

                val middle =
                    Offset(size.width / 2f, size.height / 2f)

                val radius =
                    size.minDimension / 2f

                // soft sky-blue glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            skyColor.copy(alpha = 0.42f),
                            royalBlueColor.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = middle,
                        radius = radius
                    ),
                    radius = radius,
                    center = middle
                )

                // breathing ring
                drawCircle(
                    color = blueColor.copy(alpha = 0.65f),
                    radius = radius * 0.64f * pulse,
                    center = middle,
                    style = Stroke(width = 2.5.dp.toPx())
                )

                // luminous core
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            pureWhiteColor.copy(alpha = 0.98f),
                            skyColor.copy(alpha = 0.85f)
                        ),
                        center = middle,
                        radius = radius * 0.25f * pulse
                    ),
                    radius = radius * 0.25f * pulse,
                    center = middle
                )

                // smooth accent arc
                drawArc(
                    color = royalBlueColor.copy(alpha = 0.72f),
                    startAngle = -35f,
                    sweepAngle = 95f,
                    useCenter = false,
                    topLeft = Offset(
                        middle.x - radius * 0.84f,
                        middle.y - radius * 0.84f
                    ),
                    size = Size(radius * 1.68f, radius * 1.68f),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                )
            }

            Spacer(
                modifier = Modifier.height(22.dp)
            )

            Text(
                text = "FRIDAY",
                color = FridayText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp
            )

            Spacer(
                modifier = Modifier.height(22.dp)
            )

            LinearProgressIndicator(
                modifier = Modifier
                    .width(96.dp)
                    .height(4.dp)
                    .clip(CircleShape),
                color = FridayRoyalBlue,
                trackColor = FridayCardLight
            )
        }
    }
}
