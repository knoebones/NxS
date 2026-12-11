package com.nuvio.tv.livetv.ui

import java.util.Locale

/**
 * NxS: IPTV providers with thousands of channels name their groups by country, like
 * "USA | SPORTS", "|UK| NEWS", "CA: Entertainment" or "MEXICO - Deportes". This reads that
 * country off a group's name so the guide can show one country's groups at a time (the rest stay
 * one tap away under Country). Groups that don't follow the pattern are listed under "Other".
 * Providers that don't name groups this way get no Country choice at all.
 */
internal object GroupCountry {
    const val ALL = "ALL"
    const val OTHER = "OTHER"

    data class Parsed(val country: String, val rest: String)

    private val separators = setOf('|', ':', '-', '–', '—', '»', '•', '/', ']', ')')

    /** Short tags that come first in names but aren't countries. */
    private val notCountries = setOf(
        "HD", "FHD", "UHD", "SD", "HEVC", "VIP", "PPV", "TV", "NEW", "THE", "ALL", "MY", "TOP",
        "NBA", "NFL", "MLB", "NHL", "EPL", "UFC", "WWE", "MLS", "NCAA", "ESPN", "DAZN", "BEIN",
        "VOD", "LIVE", "EVENT", "EVENTS", "SPORT", "SPORTS", "NEWS", "KIDS", "MOVIES", "MUSIC",
        "ADULT", "XXX", "RADIO", "BACKUP", "RAW", "LOCAL", "FOX", "NBC", "CBS", "ABC", "CNN", "BBC", "SKY"
    )

    /** Country names (and a few regions) that providers spell out in full. */
    private val longNames = setOf(
        "CANADA", "MEXICO", "LATINO", "LATIN", "LATAM", "ARABIC", "ARAB", "AFRICA", "FRANCE", "GERMANY",
        "ITALY", "SPAIN", "PORTUGAL", "BRAZIL", "BRASIL", "INDIA", "TURKEY", "POLAND", "IRELAND",
        "SCOTLAND", "ENGLAND", "NETHERLANDS", "BELGIUM", "SWEDEN", "NORWAY", "DENMARK", "FINLAND",
        "GREECE", "ROMANIA", "ALBANIA", "SERBIA", "CROATIA", "BOSNIA", "RUSSIA", "UKRAINE", "PAKISTAN",
        "BANGLA", "BANGLADESH", "PHILIPPINES", "VIETNAM", "THAILAND", "KOREA", "JAPAN", "CHINA",
        "AUSTRALIA", "ARGENTINA", "CHILE", "COLOMBIA", "PERU", "VENEZUELA", "CARIBBEAN", "AFGHAN",
        "IRAN", "ISRAEL", "KURDISH", "SOMALIA", "ETHIOPIA", "NIGERIA", "GHANA", "KENYA", "SOUTHAFRICA",
        "SWISS", "SWITZERLAND", "AUSTRIA", "HUNGARY", "CZECH", "SLOVAKIA", "BULGARIA", "MALTA",
        "CYPRUS", "PUNJABI", "HINDI", "TAMIL", "URDU", "PERSIAN", "PERSIA", "EXYU", "BALKAN"
    )

    /** How a tag is shown (and grouped: "US" and "USA" are the same country). */
    private val aliases = mapOf(
        "US" to "USA", "USA" to "USA", "AMERICA" to "USA",
        "UK" to "UK", "GB" to "UK", "ENGLAND" to "UK",
        "CA" to "CANADA", "CAN" to "CANADA",
        "MX" to "MEXICO", "MEX" to "MEXICO",
        "FR" to "FRANCE", "FRA" to "FRANCE",
        "DE" to "GERMANY", "GER" to "GERMANY",
        "IT" to "ITALY", "ITA" to "ITALY",
        "ES" to "SPAIN", "ESP" to "SPAIN",
        "PT" to "PORTUGAL", "POR" to "PORTUGAL",
        "BR" to "BRAZIL", "BRA" to "BRAZIL", "BRASIL" to "BRAZIL",
        "IN" to "INDIA", "IND" to "INDIA",
        "TR" to "TURKEY", "TUR" to "TURKEY",
        "PL" to "POLAND", "POL" to "POLAND",
        "IE" to "IRELAND", "IRL" to "IRELAND",
        "NL" to "NETHERLANDS", "NLD" to "NETHERLANDS",
        "AU" to "AUSTRALIA", "AUS" to "AUSTRALIA",
        "LATAM" to "LATINO", "LATIN" to "LATINO",
        "AR" to "ARABIC", "ARAB" to "ARABIC"
    )

    /** "USA" stays "USA"; "CANADA" reads "Canada". */
    fun label(country: String): String = when (country) {
        ALL -> "All countries"
        OTHER -> "Other"
        else -> if (country.length <= 3) country else country.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
    }

    /** The country tag at the start of [title] and the rest of the name, or null if it has none. */
    fun parse(title: String): Parsed? {
        var i = 0
        val s = title.trim()
        while (i < s.length && (s[i] == '|' || s[i] == '[' || s[i] == '(' || s[i] == ' ')) i++
        val start = i
        while (i < s.length && s[i].isLetter()) i++
        val token = s.substring(start, i).uppercase(Locale.US)
        if (token.length < 2 || token.length > 12) return null
        // Then a separator ("|", ":", "-"…), maybe after spaces.
        var j = i
        while (j < s.length && s[j] == ' ') j++
        if (j >= s.length || s[j] !in separators) return null
        while (j < s.length && (s[j] in separators || s[j] == ' ' || s[j] == '|')) j++
        val rest = s.substring(j).trim()
        if (rest.isEmpty()) return null
        if (token in notCountries) return null
        val country = aliases[token] ?: token
        if (token.length > 3 && country !in longNames && aliases[token] == null) return null
        return Parsed(country, rest)
    }

    /** A provider's ALL-CAPS group name, easier to read ("SPORTS HD" → "Sports HD"). */
    fun prettyRest(rest: String): String {
        val letters = rest.filter { it.isLetter() }
        if (letters.isEmpty() || letters.any { it.isLowerCase() }) return rest
        return rest.split(' ').joinToString(" ") { w ->
            if (w.count { it.isLetter() } <= 3) w else w.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
        }
    }

    data class Split(
        /** Country of each playlist group that has one. */
        val countryOf: Map<String, String>,
        /** Countries with how many groups each, most groups first ("Other" last). */
        val countries: List<Pair<String, Int>>
    )

    /**
     * Works out the countries of a playlist's groups ([ids] to names). Only used when most groups
     * follow the pattern and there are at least two countries; otherwise null (no Country choice).
     */
    fun split(groups: List<Pair<String, String>>): Split? {
        if (groups.size < 8) return null
        val parsed = groups.mapNotNull { (id, title) -> parse(title)?.let { id to it.country } }
        // A tag counts as a country when at least two groups start with it.
        val counts = parsed.groupingBy { it.second }.eachCount().filterValues { it >= 2 }
        if (counts.size < 2) return null
        val countryOf = parsed.filter { it.second in counts }.toMap()
        if (countryOf.size * 2 < groups.size) return null
        val other = groups.size - countryOf.size
        val list = counts.entries.sortedByDescending { it.value }.map { it.key to it.value } +
            (if (other > 0) listOf(OTHER to other) else emptyList())
        return Split(countryOf, list)
    }

    /** The country shown when none has been picked: the USA if there is one, else the biggest. */
    fun defaultCountry(countries: List<Pair<String, Int>>): String =
        countries.firstOrNull { it.first == "USA" }?.first ?: countries.firstOrNull()?.first ?: ALL
}
