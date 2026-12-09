package com.lumen.ui.theme

import android.content.Context
import android.graphics.Typeface as AndroidTypeface
import android.graphics.fonts.Font as PlatformFont
import android.graphics.fonts.FontFamily as PlatformFontFamily
import android.graphics.fonts.FontStyle as PlatformFontStyle
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.EmojiSupportMatch
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.lumen.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private object IosEmojiTypefaceLoader : AndroidFont.TypefaceLoader {
    private val emojiLock = Any()

    @Volatile
    private var cachedEmojiFamily: Any? = null
    private val typefaceCache = ConcurrentHashMap<Pair<Int, Int>, AndroidTypeface>()

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun emojiFamily(context: Context): PlatformFontFamily {
        (cachedEmojiFamily as? PlatformFontFamily)?.let { return it }
        synchronized(emojiLock) {
            (cachedEmojiFamily as? PlatformFontFamily)?.let { return it }
            val emojiFont = PlatformFont.Builder(context.resources, R.font.ios_color_emoji).build()
            return PlatformFontFamily.Builder(emojiFont).build().also {
                cachedEmojiFamily = it
            }
        }
    }

    override fun loadBlocking(context: Context, font: AndroidFont): AndroidTypeface? {
        if (font !is IosEmojiBackedFont) return null
        val key = font.resId to font.weight.weight
        typefaceCache[key]?.let { return it }
        val built = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val res = context.resources
                val iosEmoji = emojiFamily(context)
                if (font.resId == R.font.ios_color_emoji) {
                    AndroidTypeface.CustomFallbackBuilder(iosEmoji).build()
                } else {
                    val primaryFont = PlatformFont.Builder(res, font.resId)
                        .setWeight(font.weight.weight)
                        .setSlant(PlatformFontStyle.FONT_SLANT_UPRIGHT)
                        .build()
                    val primaryFamily = PlatformFontFamily.Builder(primaryFont).build()
                    AndroidTypeface.CustomFallbackBuilder(primaryFamily)
                        .addCustomFallback(iosEmoji)
                        .setStyle(PlatformFontStyle(font.weight.weight, PlatformFontStyle.FONT_SLANT_UPRIGHT))
                        .build()
                }
            }.getOrNull()
        } else {
            null
        } ?: ResourcesCompat.getFont(context, font.resId)
        if (built != null) {
            typefaceCache.putIfAbsent(key, built)
        }
        return built
    }

    override suspend fun awaitLoad(context: Context, font: AndroidFont): AndroidTypeface? =
        withContext(Dispatchers.IO) { loadBlocking(context, font) }
}

private class IosEmojiBackedFont(
    val resId: Int,
    override val weight: FontWeight,
    override val style: FontStyle = FontStyle.Normal
) : AndroidFont(FontLoadingStrategy.Blocking, IosEmojiTypefaceLoader, FontVariation.Settings()) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IosEmojiBackedFont) return false
        return resId == other.resId && weight == other.weight && style == other.style
    }

    override fun hashCode(): Int {
        var result = resId
        result = 31 * result + weight.hashCode()
        result = 31 * result + style.hashCode()
        return result
    }
}

private fun emojiBackedFont(resId: Int, weight: FontWeight): Font =
    IosEmojiBackedFont(resId = resId, weight = weight)

/** Apple iOS Color Emoji font family (CBDT/CBLC) for explicit emoji spans. */
val IosEmoji = FontFamily(
    listOf(
        emojiBackedFont(R.font.ios_color_emoji, FontWeight.Normal),
        emojiBackedFont(R.font.ios_color_emoji, FontWeight.Medium),
        emojiBackedFont(R.font.ios_color_emoji, FontWeight.SemiBold),
        emojiBackedFont(R.font.ios_color_emoji, FontWeight.Bold),
        emojiBackedFont(R.font.ios_color_emoji, FontWeight.ExtraBold)
    )
)

private val VazirmatnFonts = listOf(
    emojiBackedFont(R.font.vazirmatn_regular, FontWeight.Normal),
    emojiBackedFont(R.font.vazirmatn_medium, FontWeight.Medium),
    emojiBackedFont(R.font.vazirmatn_semibold, FontWeight.SemiBold),
    emojiBackedFont(R.font.vazirmatn_bold, FontWeight.Bold),
    emojiBackedFont(R.font.vazirmatn_bold, FontWeight.ExtraBold)
)

/** Authentic Vazirmatn family for Persian text with iOS color emoji fallback. */
val VazirmatnFamily = FontFamily(VazirmatnFonts)

private val InterFonts = listOf(
    emojiBackedFont(R.font.inter_regular, FontWeight.Normal),
    emojiBackedFont(R.font.inter_medium, FontWeight.Medium),
    emojiBackedFont(R.font.inter_semibold, FontWeight.SemiBold),
    emojiBackedFont(R.font.inter_bold, FontWeight.Bold),
    emojiBackedFont(R.font.inter_extrabold, FontWeight.ExtraBold)
)

/** True static Inter family with full weights and iOS color emoji fallback. */
val Inter = FontFamily(InterFonts)

/** Alias so any caller using LumenSans gets the real Inter font family with iOS emoji fallback. */
val LumenSans = Inter

private val MonoFonts = listOf(
    emojiBackedFont(R.font.jetbrains_mono_regular, FontWeight.Normal),
    emojiBackedFont(R.font.jetbrains_mono_medium, FontWeight.Medium),
    emojiBackedFont(R.font.jetbrains_mono_bold, FontWeight.Bold),
    emojiBackedFont(R.font.jetbrains_mono_bold, FontWeight.ExtraBold)
)

/** Figures that tick (timer, speed, ping), addresses, keys and log lines with iOS emoji fallback. */
val LumenMono = FontFamily(MonoFonts)

private val NativeEmojiPlatformStyle = PlatformTextStyle(emojiSupportMatch = EmojiSupportMatch.None)

private fun TextStyle.lumen() = copy(fontFamily = Inter, platformStyle = NativeEmojiPlatformStyle)
private fun TextStyle.persian() = copy(fontFamily = VazirmatnFamily, letterSpacing = 0.sp, platformStyle = NativeEmojiPlatformStyle)

private val Base = Typography()

val Typography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 64.sp, lineHeight = 64.sp, letterSpacing = (-3).sp).lumen(),
    displayMedium = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 48.sp, lineHeight = 50.sp, letterSpacing = (-2).sp).lumen(),
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 42.sp, letterSpacing = (-1.5).sp).lumen(),
    headlineLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-1.2).sp).lumen(),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-.8).sp).lumen(),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.26).sp
    ).lumen(),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp).lumen(),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp).lumen(),
    titleSmall = Base.titleSmall.lumen(),
    bodyLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp).lumen(),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp).lumen(),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp).lumen(),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp).lumen(),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp).lumen(),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.72.sp
    ).lumen()
)

val PersianTypography = Typography.copy(
    displayLarge = Typography.displayLarge.persian(),
    displayMedium = Typography.displayMedium.persian(),
    displaySmall = Typography.displaySmall.persian(),
    headlineLarge = Typography.headlineLarge.persian(),
    headlineMedium = Typography.headlineMedium.persian(),
    headlineSmall = Typography.headlineSmall.persian(),
    titleLarge = Typography.titleLarge.persian(),
    titleMedium = Typography.titleMedium.persian(),
    titleSmall = Typography.titleSmall.persian(),
    bodyLarge = Typography.bodyLarge.persian(),
    bodyMedium = Typography.bodyMedium.persian(),
    bodySmall = Typography.bodySmall.persian(),
    labelLarge = Typography.labelLarge.persian(),
    labelMedium = Typography.labelMedium.persian(),
    labelSmall = Typography.labelSmall.persian()
)

val LumenTypography = Typography
