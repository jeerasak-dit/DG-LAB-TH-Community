package com.dglab.android.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

val LocalIsEnglish = compositionLocalOf { false }

@Composable
fun tr(th: String, en: String): String = if (LocalIsEnglish.current) en else th
