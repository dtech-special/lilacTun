package com.lilactun.app.ui.theme

import android.content.Context
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt
import androidx.compose.ui.text.ExperimentalTextApi

/**
 * Вариативный шрифт Google Sans Flex (res/font/google_sans_flex.ttf).
 * Если файл не добавлен в проект, используется системный шрифт.
 */
object FlexFont {
    private val cache = HashMap<Long, FontFamily>()

    private fun resId(context: Context): Int =
        context.resources.getIdentifier("google_sans_flex", "font", context.packageName)

    @OptIn(ExperimentalTextApi::class)
    fun family(context: Context, weight: Int, round: Float): FontFamily {
        val id = resId(context)
        if (id == 0) return FontFamily.Default
        val w = weight.coerceIn(100, 1000)
        val r = round.coerceIn(0f, 100f)
        val key = (w.toLong() shl 16) or r.roundToInt().toLong()
        return cache.getOrPut(key) {
            FontFamily(
                Font(
                    resId = id,
                    weight = FontWeight(w),
                    variationSettings = FontVariation.Settings(
                        FontVariation.weight(w),
                        FontVariation.Setting("ROND", r)
                    )
                )
            )
        }
    }
}

@Composable
fun rememberLilacTypography(): Typography {
    val context = LocalContext.current
    return remember(context) {
        val base = Typography()
        fun TextStyle.flex(weight: Int): TextStyle =
            copy(fontFamily = FlexFont.family(context, weight, 0f), fontWeight = FontWeight(weight))
        Typography(
            displayLarge = base.displayLarge.flex(500),
            displayMedium = base.displayMedium.flex(500),
            displaySmall = base.displaySmall.flex(500),
            headlineLarge = base.headlineLarge.flex(600),
            headlineMedium = base.headlineMedium.flex(600),
            headlineSmall = base.headlineSmall.flex(600),
            titleLarge = base.titleLarge.flex(600),
            titleMedium = base.titleMedium.flex(600),
            titleSmall = base.titleSmall.flex(600),
            bodyLarge = base.bodyLarge.flex(400),
            bodyMedium = base.bodyMedium.flex(400),
            bodySmall = base.bodySmall.flex(400),
            labelLarge = base.labelLarge.flex(500),
            labelMedium = base.labelMedium.flex(500),
            labelSmall = base.labelSmall.flex(500)
        )
    }
}

/**
 * Стиль, у которого оси weight и ROND плавно (пружиной) переходят
 * между «спокойным» и «активным» состоянием.
 */
@Composable
fun animatedFlexStyle(
    base: TextStyle,
    active: Boolean,
    idleWeight: Int = 400,
    activeWeight: Int = 800,
    idleRound: Float = 0f,
    activeRound: Float = 100f
): TextStyle {
    val context = LocalContext.current
    val spec = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)
    val weight by animateFloatAsState(if (active) activeWeight.toFloat() else idleWeight.toFloat(), spec, label = "flexWeight")
    val round by animateFloatAsState(if (active) activeRound else idleRound, spec, label = "flexRound")
    val w = (weight / 10f).roundToInt() * 10
    val r = (round / 5f).roundToInt() * 5f
    val family = remember(w, r) { FlexFont.family(context, w, r) }
    return base.copy(fontFamily = family, fontWeight = FontWeight(w.coerceIn(100, 900)))
}
