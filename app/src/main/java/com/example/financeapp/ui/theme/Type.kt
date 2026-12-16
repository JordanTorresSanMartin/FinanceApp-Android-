package com.example.financeapp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Escala tipográfica con "énfasis" al estilo Material 3 Expressive: títulos y
 * etiquetas con más peso y tracking ajustado, cifras display grandes y densas.
 * Esto da la personalidad tipográfica del lenguaje expressive en toda la app.
 * "tnum": dígitos de ancho fijo, así los montos no bailan al animarse ni desalinean columnas.
 */
val ExpressiveTypography = Typography(
    displayLarge = TextStyle(fontFeatureSettings = "tnum", fontSize = 57.sp, lineHeight = 64.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontFeatureSettings = "tnum", fontSize = 45.sp, lineHeight = 52.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.25).sp),
    displaySmall = TextStyle(fontFeatureSettings = "tnum", fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Black, letterSpacing = 0.sp),

    headlineLarge = TextStyle(fontFeatureSettings = "tnum", fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.sp),
    headlineMedium = TextStyle(fontFeatureSettings = "tnum", fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.sp),
    headlineSmall = TextStyle(fontFeatureSettings = "tnum", fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),

    titleLarge = TextStyle(fontFeatureSettings = "tnum", fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
    titleMedium = TextStyle(fontFeatureSettings = "tnum", fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.15.sp),
    titleSmall = TextStyle(fontFeatureSettings = "tnum", fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),

    bodyLarge = TextStyle(fontFeatureSettings = "tnum", fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.5.sp),
    bodyMedium = TextStyle(fontFeatureSettings = "tnum", fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.25.sp),
    bodySmall = TextStyle(fontFeatureSettings = "tnum", fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.4.sp),

    labelLarge = TextStyle(fontFeatureSettings = "tnum", fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFeatureSettings = "tnum", fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontFeatureSettings = "tnum", fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
)
