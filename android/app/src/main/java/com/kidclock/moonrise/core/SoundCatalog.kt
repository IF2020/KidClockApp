package com.kidclock.moonrise.core

/** A bundled lullaby: a public-domain piece stored as a tiny MIDI file in res/raw (see docs/SOUNDS.md). */
data class Lullaby(val id: String, val title: String, val composer: String)

/** Everything the sleep-sound player can play. Stored in settings as a short string id. */
sealed class SoundChoice {
    data class LullabyChoice(val name: String) : SoundChoice()
    data class Noise(val kind: NoiseKind) : SoundChoice()
    /** A file name inside the app's imported sounds folder. */
    data class File(val name: String) : SoundChoice()

    val id: String
        get() = when (this) {
            is LullabyChoice -> "lullaby:$name"
            is Noise -> "noise:${kind.name.lowercase()}"
            is File -> "file:$name"
        }

    val title: String
        get() = when (this) {
            is LullabyChoice -> SoundCatalog.lullabies.firstOrNull { it.id == name }?.title ?: name
            is Noise -> kind.label
            is File -> SoundCatalog.displayName(name)
        }

    companion object {
        fun fromId(id: String): SoundChoice? {
            val i = id.indexOf(':')
            if (i <= 0) return null
            val value = id.substring(i + 1)
            return when (id.substring(0, i)) {
                "lullaby" -> LullabyChoice(value)
                "noise" -> NoiseKind.entries.firstOrNull { it.name.lowercase() == value }?.let { Noise(it) }
                "file" -> File(value)
                else -> null
            }
        }
    }
}

object SoundCatalog {
    val lullabies = listOf(
        Lullaby("brahms_lullaby", "Lullaby (Wiegenlied)", "Brahms"),
        Lullaby("mozart_twinkle", "Twinkle Twinkle (Ah vous dirai-je, Maman)", "Mozart"),
        Lullaby("bach_prelude", "Prelude in C", "J. S. Bach"),
        Lullaby("pachelbel_canon", "Canon in D", "Pachelbel"),
        Lullaby("greensleeves", "Greensleeves", "Traditional"),
    )

    val defaultChoice: SoundChoice = SoundChoice.LullabyChoice("brahms_lullaby")

    private val midiExtensions = setOf("mid", "midi", "kar")

    fun isMidi(fileName: String): Boolean = fileName.substringAfterLast('.', "").lowercase() in midiExtensions

    fun displayName(fileName: String): String =
        if ('.' in fileName) fileName.substringBeforeLast('.') else fileName

    /** A file name that doesn't clash with ones already imported: "Song.mp3", "Song 2.mp3", ... */
    fun uniqueName(name: String, existing: Set<String>): String {
        val cleaned = name.replace('/', '-').replace(':', '-').ifBlank { "Sound" }
        if (cleaned !in existing) return cleaned
        val base = displayName(cleaned)
        val ext = if ('.' in cleaned) cleaned.substringAfterLast('.') else ""
        var n = 2
        while (true) {
            val candidate = if (ext.isEmpty()) "$base $n" else "$base $n.$ext"
            if (candidate !in existing) return candidate
            n++
        }
    }
}
