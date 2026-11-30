package com.example.data

import java.text.BreakIterator
import java.text.Normalizer

/**
 * Keypad matching utilities:
 * 1) Classic Multi-Tap character mapping (ABC) for text search in Contacts.
 * 2) ITU E.161 numeric T9 matching for quick suggestions on the Telefono keypad.
 */
object T9Matcher {

    val MULTI_TAP_MAP: Map<Char, List<Char>> = mapOf(
        '1' to listOf('1', '.', '-', '\'', '_'),
        '2' to listOf('a', 'b', 'c', '2'),
        '3' to listOf('d', 'e', 'f', '3'),
        '4' to listOf('g', 'h', 'i', '4'),
        '5' to listOf('j', 'k', 'l', '5'),
        '6' to listOf('m', 'n', 'o', '6'),
        '7' to listOf('p', 'q', 'r', 's', '7'),
        '8' to listOf('t', 'u', 'v', '8'),
        '9' to listOf('w', 'x', 'y', 'z', '9'),
        '0' to listOf(' ', '0'),
    )

    fun multiTapCandidatesFor(key: Char): List<Char>? = MULTI_TAP_MAP[key]

    fun charToT9Digit(c: Char): Char? {
        val base = stripDiacritic(c).lowercaseChar()
        return when (base) {
            in '0'..'9' -> base
            'a', 'b', 'c' -> '2'
            'd', 'e', 'f' -> '3'
            'g', 'h', 'i' -> '4'
            'j', 'k', 'l' -> '5'
            'm', 'n', 'o' -> '6'
            'p', 'q', 'r', 's' -> '7'
            't', 'u', 'v' -> '8'
            'w', 'x', 'y', 'z' -> '9'
            else -> null
        }
    }

    fun stripDiacritic(c: Char): Char {
        if (c.code < 128) return c
        val normalized = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
        return normalized.firstOrNull {
            !Character.isISOControl(it) && Character.getType(it) != Character.NON_SPACING_MARK.toInt()
        } ?: c
    }

    fun normalizePhoneNumber(raw: String): String {
        val sb = StringBuilder(raw.length)
        raw.forEachIndexed { idx, ch ->
            when {
                ch.isDigit() -> sb.append(ch)
                ch == '+' && idx == 0 -> sb.append(ch)
                ch == '*' || ch == '#' -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun computeInitials(name: String): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "#"

        // Prefer real letters/digits so names like "Mamma ❤️" or "😊 Mario" get clean initials ("MA")
        val alphaWords = trimmed
            .split(Regex("\\s+"))
            .map { word -> extractAlphanumericCodePoints(word) }
            .filter { it.isNotEmpty() }

        if (alphaWords.size >= 2) {
            return codePointToUpperString(alphaWords.first().first()) +
                codePointToUpperString(alphaWords.last().first())
        }
        if (alphaWords.size == 1) {
            return alphaWords[0]
                .take(2)
                .joinToString("") { codePointToUpperString(it) }
        }

        // Emoji-only or symbol-only contact name: keep the full first grapheme cluster intact
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(trimmed)
        val start = iterator.first()
        val end = iterator.next()
        return if (end != BreakIterator.DONE && end > start) {
            trimmed.substring(start, end)
        } else {
            "#"
        }
    }

    private fun extractAlphanumericCodePoints(text: String): List<Int> {
        val result = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (Character.isLetterOrDigit(cp)) {
                result.add(cp)
            }
            i += Character.charCount(cp)
        }
        return result
    }

    private fun codePointToUpperString(codePoint: Int): String {
        return String(Character.toChars(Character.toUpperCase(codePoint)))
    }

    fun sortContactsForDisplay(
        contacts: List<Contact>,
        favoriteOrder: List<String> = emptyList(),
    ): List<Contact> {
        if (favoriteOrder.isEmpty()) {
            return contacts.sortedWith(
                compareByDescending<Contact> { it.isStarred }
                    .thenBy { it.displayName.lowercase() }
            )
        }
        val (exactRank, contactIdRank) = buildFavoriteRankMaps(favoriteOrder)
        return contacts.sortedWith(
            compareByDescending<Contact> { it.isStarred }
                .thenBy { resolveFavoriteRank(it, exactRank, contactIdRank) }
                .thenBy { it.displayName.lowercase() }
        )
    }

    private fun buildFavoriteRankMaps(favoriteOrder: List<String>): Pair<Map<String, Int>, Map<Long, Int>> {
        val exactRank = HashMap<String, Int>(favoriteOrder.size * 2)
        val contactIdRank = HashMap<Long, Int>(favoriteOrder.size * 2)
        favoriteOrder.forEachIndexed { idx, key ->
            exactRank.putIfAbsent(key, idx)
            val sep = key.indexOf('|')
            if (sep > 0) {
                key.substring(0, sep).toLongOrNull()?.let { cid ->
                    contactIdRank.putIfAbsent(cid, idx)
                }
            }
        }
        return exactRank to contactIdRank
    }

    private fun resolveFavoriteRank(
        contact: Contact,
        exactRank: Map<String, Int>,
        contactIdRank: Map<Long, Int>,
    ): Int {
        if (!contact.isStarred) return Int.MAX_VALUE
        return exactRank[contact.favoriteOrderKey]
            ?: contactIdRank[contact.contactId]
            ?: Int.MAX_VALUE
    }

    /**
     * Text-based contact search used on the Contatti screen (accent-insensitive).
     * Ranks: full-name prefix > word prefix > multi-word prefix > name substring > phone number match.
     */
    fun filterByText(
        contacts: List<Contact>,
        rawQuery: String,
        favoriteOrder: List<String> = emptyList(),
    ): List<ContactMatch> {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return sortContactsForDisplay(contacts, favoriteOrder)
                .map { ContactMatch(contact = it) }
        }

        val normQuery = buildString(trimmed.length) {
            trimmed.forEach { append(stripDiacritic(it).lowercaseChar()) }
        }
        val queryTokens = normQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val cleanPhoneQuery = normalizePhoneNumber(trimmed)

        val results = ArrayList<ContactMatch>(contacts.size)
        for (contact in contacts) {
            val normName = buildString(contact.displayName.length) {
                contact.displayName.forEach { append(stripDiacritic(it).lowercaseChar()) }
            }

            var bestScore = Int.MAX_VALUE
            var bestNameIndices: Set<Int> = emptySet()
            var bestNumberRange: IntRange? = null

            // 1. Exact full-name prefix
            if (normName.startsWith(normQuery)) {
                bestScore = 0
                bestNameIndices = (0 until normQuery.length).toSet()
            } else {
                // 2. Word-boundary prefix match for full query
                val wordStartIdx = findWordStartMatch(normName, normQuery)
                if (wordStartIdx != null) {
                    bestScore = 10 + wordStartIdx
                    bestNameIndices = (wordStartIdx until wordStartIdx + normQuery.length).toSet()
                } else if (queryTokens.size > 1) {
                    // 3. Multi-word query (e.g. "ma ro" matches "Marco Rossi")
                    val multiMatch = matchAllTokens(normName, queryTokens)
                    if (multiMatch != null) {
                        bestScore = 20
                        bestNameIndices = multiMatch
                    }
                }

                // 4. General substring match inside name
                if (bestScore == Int.MAX_VALUE) {
                    val subIdx = normName.indexOf(normQuery)
                    if (subIdx >= 0) {
                        bestScore = 30 + subIdx
                        bestNameIndices = (subIdx until subIdx + normQuery.length).toSet()
                    }
                }
            }

            // 5. Fallback / bonus match on phone number digits if query contains digits
            if (cleanPhoneQuery.isNotEmpty() && cleanPhoneQuery.any { it.isDigit() }) {
                val numberRange = findNumberMatchRange(contact.phoneNumber, cleanPhoneQuery)
                if (numberRange != null) {
                    bestNumberRange = numberRange
                    val numScore = 40 + numberRange.first
                    if (numScore < bestScore) {
                        bestScore = numScore
                    }
                }
            }

            if (bestScore != Int.MAX_VALUE) {
                results.add(
                    ContactMatch(
                        contact = contact,
                        nameMatchIndices = bestNameIndices,
                        numberMatchRange = bestNumberRange,
                        score = bestScore,
                    )
                )
            }
        }

        val (exactRank, contactIdRank) = if (favoriteOrder.isNotEmpty()) {
            buildFavoriteRankMaps(favoriteOrder)
        } else {
            emptyMap<String, Int>() to emptyMap<Long, Int>()
        }

        return results.sortedWith(
            compareBy<ContactMatch> { it.score }
                .thenByDescending { it.contact.isStarred }
                .thenBy { resolveFavoriteRank(it.contact, exactRank, contactIdRank) }
                .thenBy { it.contact.displayName.lowercase() }
        )
    }

    /**
     * Text-based search for Recent Calls (accent-insensitive name or phone number),
     * preserving chronological order (most recent first).
     */
    fun filterRecentsByText(recents: List<RecentCall>, rawQuery: String): List<RecentCall> {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return recents

        val normQuery = buildString(trimmed.length) {
            trimmed.forEach { append(stripDiacritic(it).lowercaseChar()) }
        }
        val queryTokens = normQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val cleanPhoneQuery = normalizePhoneNumber(trimmed)

        return recents.filter { recent ->
            val normName = buildString(recent.displayName.length) {
                recent.displayName.forEach { append(stripDiacritic(it).lowercaseChar()) }
            }
            val nameMatches = normName.startsWith(normQuery) ||
                findWordStartMatch(normName, normQuery) != null ||
                (queryTokens.size > 1 && matchAllTokens(normName, queryTokens) != null) ||
                normName.contains(normQuery)

            val numberMatches = cleanPhoneQuery.isNotEmpty() &&
                cleanPhoneQuery.any { it.isDigit() } &&
                findNumberMatchRange(recent.phoneNumber, cleanPhoneQuery) != null

            nameMatches || numberMatches
        }
    }

    private fun findWordStartMatch(normName: String, normQuery: String): Int? {
        var searchFrom = 0
        while (searchFrom <= normName.length - normQuery.length) {
            val found = normName.indexOf(normQuery, startIndex = searchFrom)
            if (found < 0) return null
            if (found == 0 || isWordSeparator(normName[found - 1])) {
                return found
            }
            searchFrom = found + 1
        }
        return null
    }

    private fun matchAllTokens(normName: String, tokens: List<String>): Set<Int>? {
        val matched = mutableSetOf<Int>()
        for (token in tokens) {
            val wordIdx = findWordStartMatch(normName, token)
            val idx = wordIdx ?: normName.indexOf(token)
            if (idx < 0) return null
            for (i in idx until idx + token.length) {
                matched.add(i)
            }
        }
        return matched
    }

    private fun isWordSeparator(ch: Char): Boolean {
        return ch.isWhitespace() || ch == '-' || ch == '_' || ch == '\'' || ch == '.'
    }

    /**
     * Numeric T9 matching used on the Telefono (Dialpad) screen when dialing digits.
     */
    fun filterAndRank(contacts: List<Contact>, rawQuery: String): List<ContactMatch> {
        val query = rawQuery.trim()
        if (query.isEmpty()) {
            return contacts.map { ContactMatch(contact = it) }
        }

        val cleanDigitsQuery = normalizePhoneNumber(query)
        val digitsOnlyQuery = query.filter { it.isDigit() }
        val isPureT9Digits = query.all { it in '2'..'9' }

        val results = ArrayList<ContactMatch>(contacts.size)
        for (contact in contacts) {
            var bestScore = Int.MAX_VALUE
            var bestNameIndices: Set<Int> = emptySet()
            var bestNumberRange: IntRange? = null

            if (isPureT9Digits && digitsOnlyQuery.isNotEmpty()) {
                val nameMatch = matchNameByT9(contact.displayName, digitsOnlyQuery)
                if (nameMatch != null) {
                    bestScore = minOf(bestScore, nameMatch.score)
                    bestNameIndices = nameMatch.indices
                }
            }

            if (cleanDigitsQuery.isNotEmpty()) {
                val numberRange = findNumberMatchRange(contact.phoneNumber, cleanDigitsQuery)
                if (numberRange != null) {
                    val numberScore = if (numberRange.first == 0) 20 else 40 + numberRange.first
                    if (numberScore < bestScore) {
                        bestScore = numberScore
                    }
                    bestNumberRange = numberRange
                }
            }

            if (bestScore != Int.MAX_VALUE) {
                results.add(
                    ContactMatch(
                        contact = contact,
                        nameMatchIndices = bestNameIndices,
                        numberMatchRange = bestNumberRange,
                        score = bestScore,
                    )
                )
            }
        }

        return results.sortedWith(
            compareBy<ContactMatch> { it.score }
                .thenBy { it.contact.displayName.lowercase() }
        )
    }

    private data class NameT9Result(val indices: Set<Int>, val score: Int)

    private fun matchNameByT9(displayName: String, t9Query: String): NameT9Result? {
        val t9Chars = StringBuilder(displayName.length)
        val origIndices = IntArray(displayName.length)
        val isWordStart = BooleanArray(displayName.length)
        var count = 0
        var nextIsWordStart = true

        displayName.forEachIndexed { idx, ch ->
            val digit = charToT9Digit(ch)
            if (digit != null) {
                t9Chars.append(digit)
                origIndices[count] = idx
                isWordStart[count] = nextIsWordStart
                count++
                nextIsWordStart = false
            } else if (isWordSeparator(ch)) {
                nextIsWordStart = true
            }
        }

        if (count < t9Query.length) return null
        val t9String = t9Chars.toString()

        if (t9String.startsWith(t9Query)) {
            val matched = (0 until t9Query.length).map { origIndices[it] }.toSet()
            return NameT9Result(indices = matched, score = 0)
        }

        var searchFrom = 0
        while (searchFrom <= count - t9Query.length) {
            val found = t9String.indexOf(t9Query, startIndex = searchFrom)
            if (found < 0) break
            if (isWordStart[found]) {
                val matched = (found until found + t9Query.length).map { origIndices[it] }.toSet()
                return NameT9Result(indices = matched, score = 10 + found)
            }
            searchFrom = found + 1
        }

        val wordStartPositions = (0 until count).filter { isWordStart[it] }
        if (wordStartPositions.size >= t9Query.length) {
            val initialsT9 = buildString {
                wordStartPositions.forEach { pos -> append(t9String[pos]) }
            }
            val initialFound = initialsT9.indexOf(t9Query)
            if (initialFound >= 0) {
                val matched = (initialFound until initialFound + t9Query.length)
                    .map { origIndices[wordStartPositions[it]] }
                    .toSet()
                return NameT9Result(indices = matched, score = 15 + initialFound)
            }
        }

        val anyIndex = t9String.indexOf(t9Query)
        if (anyIndex >= 0) {
            val matched = (anyIndex until anyIndex + t9Query.length).map { origIndices[it] }.toSet()
            return NameT9Result(indices = matched, score = 30 + anyIndex)
        }

        return null
    }

    private fun findNumberMatchRange(rawNumber: String, normalizedQuery: String): IntRange? {
        val cleanChars = StringBuilder(rawNumber.length)
        val origIndices = IntArray(rawNumber.length)
        var count = 0

        rawNumber.forEachIndexed { idx, ch ->
            if (ch.isDigit() || (ch == '+' && count == 0) || ch == '*' || ch == '#') {
                cleanChars.append(ch)
                origIndices[count] = idx
                count++
            }
        }

        val cleanStr = cleanChars.toString()
        val matchIdx = cleanStr.indexOf(normalizedQuery)
        if (matchIdx >= 0) {
            val startOrig = origIndices[matchIdx]
            val endOrig = origIndices[matchIdx + normalizedQuery.length - 1]
            return startOrig..endOrig
        }
        return null
    }
}
