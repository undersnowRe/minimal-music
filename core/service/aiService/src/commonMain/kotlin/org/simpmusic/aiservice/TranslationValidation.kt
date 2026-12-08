package org.simpmusic.aiservice

/** Instrumental and blank lines are excluded from both sides of the ratio. */
internal fun validateTranslatedWords(original: List<String>, translated: List<String>) {
    require(original.size == translated.size) { "Incomplete translation" }
    val pairs = original.zip(translated).filter { (text, _) -> text.isNotBlank() && text.trim() != "♫" }
    require(pairs.isNotEmpty() && pairs.none { (_, text) -> text.isBlank() }) { "Empty translation" }
    val unchanged = pairs.count { (before, after) -> before == after }
    require(unchanged.toFloat() / pairs.size <= 0.8f) { "Translation failed or input is already in the target language" }
}
