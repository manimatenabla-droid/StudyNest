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

// Semantic colour roles (not raw hex in screens): primary = actions, tertiary = doubts, surfaceVariant = muted/solved.
// Text/background pairs are chosen for at least 4.5:1 contrast in both modes.
private val Light = lightColorScheme(
  primary = Color(0xFF4F46E5), onPrimary = Color.White, primaryContainer = Color(0xFFE6E4FF), onPrimaryContainer = Color(0xFF1B1464),
  tertiary = Color(0xFFB45309), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFEDD5), onTertiaryContainer = Color(0xFF431407),
  background = Color(0xFFFBFAF8), onBackground = Color(0xFF1B1B1F), surface = Color.White, onSurface = Color(0xFF1B1B1F),
  surfaceVariant = Color(0xFFEDEBF2), onSurfaceVariant = Color(0xFF47454F), outline = Color(0xFF7A7886))
private val Dark = darkColorScheme(
  primary = Color(0xFFA5A0FF), onPrimary = Color(0xFF1B1464), primaryContainer = Color(0xFF2D2870), onPrimaryContainer = Color(0xFFE6E4FF),
  tertiary = Color(0xFFFDBA74), onTertiary = Color(0xFF431407), tertiaryContainer = Color(0xFF4A2A0A), onTertiaryContainer = Color(0xFFFFEDD5),
  background = Color(0xFF121214), onBackground = Color(0xFFE8E6EC), surface = Color(0xFF1C1C20), onSurface = Color(0xFFE8E6EC),
  surfaceVariant = Color(0xFF2A2A31), onSurfaceVariant = Color(0xFFC9C6D3), outline = Color(0xFF938F9E))

@Composable fun NestTheme(dark: Boolean, content: @Composable () -> Unit) = MaterialTheme(
  colorScheme = if (dark) Dark else Light,
  typography = Typography(
    headlineLarge = TextStyle(fontFamily = Head, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.sp),
    titleLarge = TextStyle(fontFamily = Head, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = Head, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = Body, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Body, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)),
  content = content)
