package com.example.voice

import io.github.cayde6.tinyasr.RecognitionEvent
import io.github.cayde6.tinyasr.Word

/**
 * Pure-Kotlin helpers for TinyASR streaming output reduction, multilingual digit
 * normalization (Bengali / Devanagari -> ASCII), and shopkeeper hotword biasing.
 */
object TranscriptNormalizer {

    private val BENGALI_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
    private val DEVANAGARI_DIGITS = charArrayOf('०', '१', '२', '३', '४', '५', '६', '७', '८', '९')

    /**
     * Converts Bengali (০-৯) and Devanagari (०-९) numerals to standard ASCII digits (0-9)
     * and normalizes Bengali currency symbols / extra whitespace so downstream AI bookkeeping
     * sees crystal-clear numbers.
     */
    fun normalizeForParsing(raw: String): String {
        if (raw.isBlank()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val bnIdx = BENGALI_DIGITS.indexOf(ch)
            val hiIdx = if (bnIdx < 0) DEVANAGARI_DIGITS.indexOf(ch) else -1
            when {
                bnIdx >= 0 -> sb.append(('0' + bnIdx))
                hiIdx >= 0 -> sb.append(('0' + hiIdx))
                ch == '৳' -> sb.append('₹')
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Returns up to 64 clean, non-blank, NUL-free shopkeeper biasing terms for TinyASR v0.3.0
     * `setContextPhrases(...)`. Includes core kirana/AEPS terms for the active language plus
     * top known customer names.
     */
    fun buildHotwords(
        languageCode: String,
        customerNames: List<String> = emptyList()
    ): List<String> {
        val coreTerms = when (languageCode.lowercase()) {
            "bn" -> listOf(
                "ড্রয়ার", "গাল্লা", "ব্যাংক", "জমা", "তোলা", "খরচ",
                "বাকি", "ধার", "টাকা", "কমিশন", "ভাংতি", "খুচরো",
                "হিসাব", "বিক্রি", "আয়", "ফেরত", "এইপিএস", "ইপিএস",
                "ইউপিআই", "ফোনপে", "গুগল পে", "পেটিএম", "আধার",
                "AEPS", "EPS", "UPI", "drawer", "bank", "deposit", "withdraw"
            )
            "hi" -> listOf(
                "गल्ला", "ड्रॉअर", "बैंक", "जमा", "निकासी", "खर्चा",
                "उधार", "बाकी", "कमीशन", "खुल्ला", "रुपये", "हिसाब",
                "बिक्री", "वापस", "ईपीएस", "आधार", "यूपीआई", "फोनपे",
                "AEPS", "EPS", "UPI", "drawer", "bank", "deposit", "withdraw"
            )
            else -> listOf(
                "AEPS", "EPS", "APS", "UPI", "PhonePe", "GPay", "Paytm",
                "drawer", "galla", "bank", "AEPS cash", "AEPS bank", "my bank",
                "deposit", "withdraw", "withdrawal", "transfer", "commission",
                "fee", "expense", "kharcha", "sale", "earned", "change",
                "returned", "note", "udhaar", "baki", "debt", "recovered",
                "opening", "balance", "rupees", "taka", "Aadhaar", "joma"
            )
        }

        val cleanedCustomers = customerNames
            .map { it.replace("\u0000", "").trim() }
            .filter { it.isNotBlank() && it.length <= 40 }

        return (coreTerms + cleanedCustomers)
            .map { it.replace("\u0000", "").trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(64)
    }

    /** Joins a prefix (existing text in field) with newly spoken utterance text cleanly. */
    fun joinUtterance(prefix: String, utterance: String): String {
        val left = prefix.trim()
        val right = utterance.trim()
        return when {
            left.isEmpty() -> right
            right.isEmpty() -> left
            else -> "$left $right"
        }
    }
}

/**
 * Pure-Kotlin state machine matching TinyASR's streaming event contract:
 * - Commit appends finalized words.
 * - Replace supersedes previously committed words (second-pass full-context refinement).
 * - Partial carries provisional open + tail words for live captions.
 * - EndOfUtterance flags a natural speech pause without discarding text.
 */
class TinyAsrTranscriptAccumulator {
    private val committed = mutableListOf<Word>()
    private var openPartial: List<Word> = emptyList()
    private var tailPartial: List<Word> = emptyList()

    fun applyEvents(events: List<RecognitionEvent>): Snapshot {
        var heardPause = false
        for (event in events) {
            when (event) {
                is RecognitionEvent.Commit -> {
                    committed.addAll(event.words)
                    openPartial = emptyList()
                    tailPartial = emptyList()
                }
                is RecognitionEvent.Replace -> {
                    committed.clear()
                    committed.addAll(event.words)
                    openPartial = emptyList()
                    tailPartial = emptyList()
                }
                is RecognitionEvent.Partial -> {
                    openPartial = event.open
                    tailPartial = event.tail
                }
                is RecognitionEvent.EndOfUtterance -> {
                    heardPause = true
                }
                is RecognitionEvent.Unknown -> Unit
            }
        }
        return Snapshot(
            committedText = renderWords(committed),
            liveText = renderWords(committed + openPartial + tailPartial),
            hasPause = heardPause
        )
    }

    fun finalText(): String = renderWords(committed)

    fun reset() {
        committed.clear()
        openPartial = emptyList()
        tailPartial = emptyList()
    }

    private fun renderWords(words: List<Word>): String =
        if (words.isEmpty()) "" else Word.render(words).trim()

    data class Snapshot(
        val committedText: String,
        val liveText: String,
        val hasPause: Boolean
    )
}
