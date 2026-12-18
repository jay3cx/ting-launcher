package io.github.jay3cx.ting

import android.content.pm.ApplicationInfo
import android.icu.text.Transliterator

// Pin dynamic tiles only for known system providers. Other apps retain their own identity.
internal fun systemTile(pkg: String, flags: Int): String {
    if (flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0)
        return ""
    return when (pkg) {
        "com.android.calendar",
        "com.google.android.calendar",
        "org.lineageos.etar" -> "date"
        "com.android.deskclock",
        "com.google.android.deskclock" -> "clock"
        else -> ""
    }
}

// Search keys stay in memory. ICU transliteration rules vary by Android distribution.
private val latin by lazy {
    runCatching { Transliterator.getInstance("Han-Latin; Latin-ASCII") }.getOrNull()
}

internal class Entry(val pkg: String, val label: String, val art: String) {
    private val phonetic by lazy {
        val romanized = latin?.transliterate(label).orEmpty()
        val parts = romanized.split(Regex("\\s+")).filter { it.isNotEmpty() }
        parts.joinToString("") + " " + parts.joinToString("") { it.take(1) }
    }

    fun matches(query: String): Boolean =
        query.isEmpty() ||
            label.contains(query, true) ||
            art.contains(query, true) ||
            pkg.contains(query, true) ||
            phonetic.contains(query, true)
}
