@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
package com.studynest.app.ui
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.sp
import com.studynest.app.R

// Fonts are bundled inside the APK (res/font): Inter for reading, Fraunces for warm headings. No downloads at runtime.
private fun fam(res: Int) = FontFamily(listOf(400, 500, 600, 700).map {
  Font(res, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })
val Body = fam(R.font.inter)
val Head = fam(R.font.fraunces)
private val Light = lightColorScheme(primary = Color(0xFF5B52F0), background = Color(0xFFFBFAF8), surface = Color.White, onBackground = Color(0xFF1B1B1F))
private val Dark = darkColorScheme(primary = Color(0xFF9D97FF), background = Color(0xFF121214), surface = Color(0xFF1C1C20))
@Composable fun NestTheme(dark: Boolean, content: @Composable () -> Unit) = MaterialTheme(
  colorScheme = if (dark) Dark else Light,
  typography = Typography(headlineLarge = TextStyle(fontFamily = Head, fontWeight = FontWeight.SemiBold, fontSize = 32.sp),
    titleMedium = TextStyle(fontFamily = Head, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
    bodyLarge = TextStyle(fontFamily = Body, fontSize = 16.sp, lineHeight = 24.sp), bodyMedium = TextStyle(fontFamily = Body, fontSize = 14.sp)), content = content)
