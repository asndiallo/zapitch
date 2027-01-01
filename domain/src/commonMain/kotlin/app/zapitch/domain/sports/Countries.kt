package app.zapitch.domain.sports

import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.UtcOffset

/** Providers write local times, so the country tells the time zone. Large countries use the one broadcasters use. */
internal object Countries {
    private val zoneIds =
        mapOf(
            "America/New_York" to "US USA CA CANADA NA",
            "Europe/London" to "UK GB IE",
            "Europe/Lisbon" to "PT",
            "Atlantic/Reykjavik" to "ICELAND",
            "Europe/Paris" to "FR FRANCE BE NL DE AT CH ES IT PL CZ SE SWEDEN SWE DK DENMARK NO NORWAY NOR EU EUROPE",
            "Europe/Helsinki" to "FI FINLAND FIN",
            "Europe/Athens" to "GR RO BG",
            "Europe/Istanbul" to "TR",
            "Asia/Riyadh" to "AR BEE MENA",
            "America/Mexico_City" to "MX LAT",
            "America/Sao_Paulo" to "BR",
            "Australia/Sydney" to "AU",
        )
    private val byCountry =
        zoneIds
            .flatMap { (zone, countries) -> countries.split(' ').map { it to TimeZoneContext.System.get(zone) } }
            .toMap()

    private val offsets =
        mapOf(
            "UTC" to 0,
            "GMT" to 0,
            "WET" to 0,
            "BST" to 1,
            "WEST" to 1,
            "CET" to 1,
            "CEST" to 2,
            "EET" to 2,
            "EEST" to 3,
            "EST" to -5,
            "EDT" to -4,
            "ET" to -5,
            "CST" to -6,
            "CDT" to -5,
            "MST" to -7,
            "PST" to -8,
            "PDT" to -7,
        )
    private val numericOffset = Regex("[+-]\\d{2}")

    fun zoneOf(country: String): TimeZone? = byCountry[country.uppercase()]

    fun offset(abbreviation: String): UtcOffset? {
        val hours =
            offsets[abbreviation.uppercase()]
                ?: abbreviation.takeIf(numericOffset::matches)?.toInt()
        return hours?.let { UtcOffset(hours = it) }
    }
}
