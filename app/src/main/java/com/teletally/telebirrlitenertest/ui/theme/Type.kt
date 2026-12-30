package com.teletally.telebirrlitenertest.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object TeleTallyType {
    private val F = FontFamily.SansSerif
    val FareDisplay   = TextStyle(fontFamily = F, fontSize = 44.sp,  fontWeight = FontWeight.Bold,     lineHeight = 52.sp)
    val FarePrompt    = TextStyle(fontFamily = F, fontSize = 36.sp,  fontWeight = FontWeight.Bold,     lineHeight = 44.sp)
    val CountDisplay  = TextStyle(fontFamily = F, fontSize = 42.sp,  fontWeight = FontWeight.Bold,     lineHeight = 50.sp)
    val TotalDisplay  = TextStyle(fontFamily = F, fontSize = 24.sp,  fontWeight = FontWeight.SemiBold, lineHeight = 30.sp)
    val ButtonLarge   = TextStyle(fontFamily = F, fontSize = 21.sp,  fontWeight = FontWeight.SemiBold, lineHeight = 26.sp)
    val ButtonMedium  = TextStyle(fontFamily = F, fontSize = 17.sp,  fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
    val Title         = TextStyle(fontFamily = F, fontSize = 22.sp,  fontWeight = FontWeight.SemiBold, lineHeight = 28.sp)
    val Body          = TextStyle(fontFamily = F, fontSize = 18.sp,  fontWeight = FontWeight.Normal,   lineHeight = 24.sp)
    val BodySmall     = TextStyle(fontFamily = F, fontSize = 16.sp,  fontWeight = FontWeight.Normal,   lineHeight = 22.sp)
    val Label         = TextStyle(fontFamily = F, fontSize = 13.sp,  fontWeight = FontWeight.Medium,   lineHeight = 18.sp)
    val LastMessage   = TextStyle(fontFamily = F, fontSize = 13.5.sp,fontWeight = FontWeight.Medium,   lineHeight = 18.sp)
    val RowStatus     = TextStyle(fontFamily = F, fontSize = 14.sp,  fontWeight = FontWeight.Bold,     lineHeight = 18.sp)
}