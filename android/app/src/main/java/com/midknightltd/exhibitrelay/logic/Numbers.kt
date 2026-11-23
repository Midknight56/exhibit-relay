package com.midknightltd.exhibitrelay.logic

private val accessionSeparator = Regex("[./-]")
private val leadingZeros = Regex("^0+(?=.)")

fun normalise(number: String): String = number.lowercase()
    .replace(jsSpaces, "")
    .replace('o', '0')
    .replace('i', '1')
    .replace('l', '1')
    .split(accessionSeparator)
    .joinToString(".") { it.replace(leadingZeros, "") }
