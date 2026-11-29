package com.nego.ai.ui.components

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.util.Locale

/**
 * A mic button that lets someone SAY their limit instead of typing it.
 * `EXTRA_PREFER_OFFLINE` asks Android to use on-device speech recognition
 * where the OS supports it — the same "on-device first" idea as the AI
 * agents, just applied one layer earlier, before any text exists at all.
 *
 * The recognized words are parsed for a dollar amount with a plain Kotlin
 * regex — never handed to [com.nego.ai.ai.HybridAgent]. The number this
 * button fills in is exactly as private as if it had been typed.
 */
@Composable
fun VoiceAmountButton(onAmountCents: (Int) -> Unit, tint: Color) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        matches?.firstOrNull()?.let { heard ->
            parseDollarsToCents(heard)?.let(onAmountCents)
        }
    }

    IconButton(onClick = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say your limit, e.g. \"two hundred fifty dollars\"")
        }
        runCatching { launcher.launch(intent) }
    }) {
        Icon(Icons.Filled.Mic, contentDescription = "Say your amount", tint = tint)
    }
}

/** "two hundred fifty dollars" / "$250" / "250" -> 25000 cents. Plain Kotlin, no AI. */
internal fun parseDollarsToCents(heard: String): Int? {
    val digits = Regex("""\d+(\.\d{1,2})?""").find(heard.replace(",", ""))
    if (digits != null) {
        val dollars = digits.value.toDoubleOrNull() ?: return null
        return (dollars * 100).toInt()
    }
    return parseSpokenNumberWords(heard)?.let { it * 100 }
}

private val ONES = mapOf(
    "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
    "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11,
    "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16,
    "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
)
private val TENS = mapOf(
    "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
    "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
)

private fun parseSpokenNumberWords(heard: String): Int? {
    val words = heard.lowercase(Locale.US).split(Regex("[^a-z]+")).filter { it.isNotBlank() }
    var total = 0
    var current = 0
    var found = false
    for (word in words) {
        when {
            word == "hundred" -> {
                current = if (current == 0) 100 else current * 100
                found = true
            }
            ONES.containsKey(word) -> {
                current += ONES.getValue(word)
                found = true
            }
            TENS.containsKey(word) -> {
                current += TENS.getValue(word)
                found = true
            }
            word == "dollars" || word == "dollar" -> Unit
            else -> {
                if (found) {
                    total += current
                    current = 0
                }
            }
        }
    }
    total += current
    return if (found) total else null
}
