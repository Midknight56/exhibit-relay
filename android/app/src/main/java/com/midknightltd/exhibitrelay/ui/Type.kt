package com.midknightltd.exhibitrelay.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Public Sans for words, Newsreader for titles, Courier Prime for numbers (bundled, ErLook.kt). */
object Faces {
    var words: FontFamily = ErFonts.sans
        private set
    var serif: FontFamily = ErFonts.serif
        private set
    var mono: FontFamily = ErFonts.type
        private set
}

object Type {
    val hero @Composable get() = TextStyle(fontFamily = Faces.words, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp, color = Tokens.p.text)
    val title @Composable get() = TextStyle(fontFamily = Faces.serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, color = Tokens.p.text)
    val heading @Composable get() = TextStyle(fontFamily = Faces.words, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp, color = Tokens.p.text)
    val body @Composable get() = TextStyle(fontFamily = Faces.words, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 24.sp, color = Tokens.p.text)
    val bodyBold @Composable get() = TextStyle(fontFamily = Faces.words, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp, color = Tokens.p.text)
    val small @Composable get() = TextStyle(fontFamily = Faces.words, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, color = Tokens.p.secondText)
    val smallBold @Composable get() = TextStyle(fontFamily = Faces.words, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, color = Tokens.p.secondText)
    val button get() = TextStyle(fontFamily = Faces.words, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp)
    val money @Composable get() = TextStyle(fontFamily = Faces.mono, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 22.sp, color = Tokens.p.text)
    val moneyLarge @Composable get() = TextStyle(fontFamily = Faces.mono, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, color = Tokens.p.text)
}
