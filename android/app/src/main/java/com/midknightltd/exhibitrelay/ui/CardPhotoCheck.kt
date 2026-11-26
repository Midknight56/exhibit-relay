package com.midknightltd.exhibitrelay.ui

internal enum class CardTextChange { Photo, Edit, Paste, Save }

internal fun cardPhotoAfter(previous: String?, change: CardTextChange, text: String? = null): String? =
    when (change) {
        CardTextChange.Photo -> text?.takeIf { it.isNotBlank() }
        CardTextChange.Edit -> previous.takeUnless { text.isNullOrBlank() }
        CardTextChange.Paste, CardTextChange.Save -> null
    }

private val cardWord = Regex("""(?:[$\u00a3\u20ac](?=\p{Nd}))?[\p{L}\p{M}\p{N}]+(?:[-:/_'\u2019][\p{L}\p{M}\p{N}]+|(?<=\p{Nd})[,.](?=\p{Nd})[\p{L}\p{M}\p{N}]+)*""")
private val cardDigit = Regex("""\p{Nd}""")

internal fun cardPhotoDigitWords(photo: String?): List<String>? = photo?.let {
    cardWord.findAll(it).map { match -> match.value }
        .filter(cardDigit::containsMatchIn).distinct().toList()
}
