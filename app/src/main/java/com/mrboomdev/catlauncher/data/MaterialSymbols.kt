package com.mrboomdev.catlauncher.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One icon of the bundled Material Symbols Outlined catalog.
 *
 * The app ships the same catalog (and the same keywords) as
 * fonts.google.com/icons, so picking a category icon feels like browsing
 * that site.
 */
data class SymbolIcon(
    val codepoint: Int,
    val name: String,
    /** Lowercase keyword words the icon can be found by. */
    val words: List<String>
) {
    /** The glyph of this icon in the bundled Material Symbols font. */
    val glyph: String
        get() = String(Character.toChars(codepoint))
}

/**
 * Catalog of Material Symbols Outlined icons bundled in `assets`.
 *
 * The TSV is generated from the Google Fonts icon metadata and holds one icon
 * per line: codepoint, name and its tags.
 */
object MaterialSymbols {
    private const val ASSET_NAME = "material_symbols.tsv"

    private var cached: List<SymbolIcon>? = null

    /** Loads (and then caches) the catalog. Safe to call from composition. */
    suspend fun load(context: Context): List<SymbolIcon> = withContext(Dispatchers.IO) {
        cached ?: context.assets.open(ASSET_NAME)
            .bufferedReader()
            .useLines { lines -> lines.mapNotNull(::parseLine).toList() }
            .also { cached = it }
    }

    private fun parseLine(line: String): SymbolIcon? {
        val parts = line.split('\t')

        if(parts.size < 3) {
            return null
        }

        val codepoint = parts[0].toIntOrNull() ?: return null
        val name = parts[1]

        // Hyphens and underscores in names are split for searching, so
        // "arrow_back" is found by both "arrow" and "back".
        val keywords = name.replace('-', ' ').replace('_', ' ').lowercase() +
            " " + parts[2].replace(',', ' ')

        val words = keywords.split(' ').filter { it.isNotEmpty() }

        return SymbolIcon(
            codepoint = codepoint,
            name = name,
            words = words
        )
    }

    /**
     * Filters the catalog like the Google Fonts site does: every word of the
     * query has to start a keyword of the icon. Prefix matching keeps names
     * such as `arrow_back` findable by "back" without "cat" also matching
     * "specifications".
     */
    fun search(icons: List<SymbolIcon>, query: String): List<SymbolIcon> {
        val tokens = query.lowercase()
            .trim()
            .split(' ')
            .filter { it.isNotEmpty() }

        if(tokens.isEmpty()) {
            return icons
        }

        return icons.filter { icon ->
            tokens.all { token ->
                icon.words.any { word -> word.startsWith(token) }
            }
        }
    }
}
