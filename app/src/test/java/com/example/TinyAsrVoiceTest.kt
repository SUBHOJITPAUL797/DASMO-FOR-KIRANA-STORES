package com.example

import com.example.voice.TinyAsrLanguagePack
import com.example.voice.TinyAsrTranscriptAccumulator
import com.example.voice.TranscriptNormalizer
import io.github.cayde6.tinyasr.RecognitionEvent
import io.github.cayde6.tinyasr.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TinyAsrVoiceTest {

    @Test
    fun normalizeForParsing_convertsBengaliAndDevanagariDigitsAndCurrency() {
        val bn = "ড্রয়ারে ৪০০০ ৳ জমা, ৫০০ টাকা খরচ"
        assertEquals("ড্রয়ারে 4000 ₹ জমা, 500 টাকা খরচ", TranscriptNormalizer.normalizeForParsing(bn))

        val hi = "गल्ला में ४००० जमा  १५०  खर्च"
        assertEquals("गल्ला में 4000 जमा 150 खर्च", TranscriptNormalizer.normalizeForParsing(hi))
    }

    @Test
    fun accumulator_handlesCommitPartialReplaceAndPause() {
        val acc = TinyAsrTranscriptAccumulator()

        val first = acc.applyEvents(
            listOf(
                RecognitionEvent.Partial(
                    open = listOf(Word("deposit", 0.0, 0.3)),
                    tail = listOf(Word("400", 0.3, 0.5))
                )
            )
        )
        assertEquals("", first.committedText)
        assertEquals("deposit 400", first.liveText)
        assertFalse(first.hasPause)

        val second = acc.applyEvents(
            listOf(
                RecognitionEvent.Commit(
                    words = listOf(Word("deposit", 0.0, 0.3), Word("4000", 0.3, 0.7))
                ),
                RecognitionEvent.Partial(
                    open = listOf(Word("in", 0.7, 0.9)),
                    tail = listOf(Word("drawer", 0.9, 1.2))
                )
            )
        )
        assertEquals("deposit 4000", second.committedText)
        assertEquals("deposit 4000 in drawer", second.liveText)

        // Second-pass Replace supersedes earlier committed text cleanly
        val replaced = acc.applyEvents(
            listOf(
                RecognitionEvent.Replace(
                    words = listOf(
                        Word("Deposit", 0.0, 0.3),
                        Word("4000", 0.3, 0.7),
                        Word("in", 0.7, 0.8),
                        Word("my", 0.8, 0.9),
                        Word("drawer", 0.9, 1.2),
                        Word(".", 1.2, 1.2, join = true)
                    )
                ),
                RecognitionEvent.EndOfUtterance(at = 1.4, probability = 0.92)
            )
        )
        assertEquals("Deposit 4000 in my drawer.", replaced.committedText)
        assertEquals("Deposit 4000 in my drawer.", replaced.liveText)
        assertTrue(replaced.hasPause)
        assertEquals("Deposit 4000 in my drawer.", acc.finalText())
    }

    @Test
    fun buildHotwords_capsAt64AndRemovesBlanksAndNul() {
        val customers = (1..80).map { "Customer$it\u0000" } + listOf("   ", "")
        val bnWords = TranscriptNormalizer.buildHotwords("bn", customers)
        assertTrue(bnWords.size <= 64)
        assertTrue(bnWords.all { it.isNotBlank() && '\u0000' !in it })
        assertTrue(bnWords.contains("ড্রয়ার"))
        assertTrue(bnWords.contains("Customer1"))

        val enWords = TranscriptNormalizer.buildHotwords("en", listOf("Rina", "rina"))
        assertTrue(enWords.contains("AEPS"))
        assertEquals(1, enWords.count { it.equals("rina", ignoreCase = true) })
    }

    @Test
    fun joinUtterance_avoidsDoubleSpaces() {
        assertEquals("hello", TranscriptNormalizer.joinUtterance("", "  hello  "))
        assertEquals("first second", TranscriptNormalizer.joinUtterance("first ", " second"))
        assertEquals("only", TranscriptNormalizer.joinUtterance("only", ""))
    }

    @Test
    fun languagePackFromCode_defaultsToEnglish() {
        assertEquals(TinyAsrLanguagePack.BENGALI, TinyAsrLanguagePack.fromCode("bn"))
        assertEquals(TinyAsrLanguagePack.HINDI, TinyAsrLanguagePack.fromCode("HI"))
        assertEquals(TinyAsrLanguagePack.ENGLISH, TinyAsrLanguagePack.fromCode("unknown"))
    }
}
