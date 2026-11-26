package com.midknightltd.exhibitrelay.ui

internal enum class CardTextChange { Photo, Edit, Paste, Save }

internal fun cardPhotoAfter(previous: String?, change: CardTextChange, text: String? = null): String? =
    when (change) {
        CardTextChange.Photo -> text?.takeIf { it.isNotBlank() }
        CardTextChange.Edit -> previous.takeUnless { text.isNullOrBlank() }
        CardTextChange.Paste, CardTextChange.Save -> null
    }

private val cardWord = Regex("""[\p{L}\p{M}\p{N}]+(?:[-:./_'’][\p{L}\p{M}\p{N}]+)*""")
private val cardDigit = Regex("""\p{Nd}""")

internal fun cardPhotoDigitWords(photo: String?): List<String>? = photo?.let {
    cardWord.findAll(it).map { match -> match.value }
        .filter(cardDigit::containsMatchIn).distinct().toList()
}
