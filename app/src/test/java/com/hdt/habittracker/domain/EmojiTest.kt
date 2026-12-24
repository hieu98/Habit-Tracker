package com.hdt.habittracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class EmojiTest {

    @Test
    fun `accepts exactly one emoji of any kind`() {
        val emojis = listOf(
            "🎸", "❤️", "👍🏽", "👨‍👩‍👧", "🇺🇸", "1️⃣", "#️⃣",
            "☕", "☀️", "©️", "☝🏽", "🕊️", "🏳️‍🌈", "❤️‍🔥", "👩🏽‍⚕️", "🏴󠁧󠁢󠁥󠁮󠁧󠁿",
        )
        assertEquals(emptyList<String>(), emojis.filterNot(::isSingleEmoji))
    }

    @Test
    fun `rejects anything else`() {
        val texts = listOf(
            "", " ", "\n", "a", "7", "#", "*", "é", "漢", "©", "™", "→", "★", "★️", ":)",
            "🎸🎸", "🎸a", "a🎸", "🎸 ", "🇺🇸🇺🇸", "🇺", "1️⃣1️⃣", "7️", "👨‍", "\u200D", "\uFE0F", "\uD83C",
        )
        assertEquals(emptyList<String>(), texts.filter(::isSingleEmoji))
    }
}
