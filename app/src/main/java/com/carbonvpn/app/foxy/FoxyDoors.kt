package com.carbonvpn.app.foxy

import com.carbonvpn.core.config.builder.FoxyTunnelConfig

/**
 * "More ways in", after foxhole-vpn (Dier Cohen, MIT): Firefox VPN's servers all live in Fastly's
 * 23.235.42.0/24, and every address there takes the VPN's connections on Mozilla's pass whatever
 * name the TLS hello carries. Mozilla's list names only some of them, so a network that drops a
 * location's listed address may still let another in:
 *  - .6 also exits in the United States: one more server for the US cities;
 *  - .41 exits in Hong Kong, which the list does not have: a location of its own;
 *  - .42 to .254 go to Fastly's nearest place, like the list's catch-all p.m1: the "Nearest hub"
 *    location, whose country is wherever Fastly sends this network (from Iran the Netherlands).
 * Only Mozilla's own addresses: no third-party proxies.
 */
object FoxyDoors {
    const val CATCH_ALL = "p.m1.fastly-masque.net"
    const val HUB_COUNTRY = "hub"
    const val HUB_CITY = "nearest"
    private const val BLOCK = "23.235.42."
    private const val HUB_SAMPLE = 8

    fun withDoors(countries: List<FoxyCountry>, shuffle: (List<Int>) -> List<Int> = { it.shuffled() }): List<FoxyCountry> {
        if (countries.isEmpty()) return countries
        val port = FoxyTunnelConfig.DEFAULT_PROXY_PORT
        fun door(cc: String, cn: String, city: String, cityName: String, last: Int, weight: Int) = FoxyProxyCandidate(
            countryCode = cc, countryName = cn, cityCode = city, cityName = cityName,
            host = "$BLOCK$last", hostname = CATCH_ALL, port = port, weight = weight
        )
        val out = countries.map { country ->
            if (country.code.equals("us", ignoreCase = true)) {
                country.copy(cities = country.cities.map { city ->
                    if (city.hosts.any { it.host == "${BLOCK}6" }) city
                    else city.copy(hosts = city.hosts + door(country.code, country.name, city.code, city.name, 6, 1))
                })
            } else country
        }.toMutableList()
        if (out.none { it.code.equals("hk", ignoreCase = true) }) {
            out += FoxyCountry("hk", "Hong Kong", listOf(
                FoxyCity("hkg", "Hong Kong", listOf(door("hk", "Hong Kong", "hkg", "Hong Kong", 41, 100)))
            ))
        }
        if (out.none { it.code == HUB_COUNTRY }) {
            val picks = shuffle((42..254).toList()).take(HUB_SAMPLE)
            out += FoxyCountry(HUB_COUNTRY, "Nearest hub", listOf(
                FoxyCity(HUB_CITY, "Nearest hub", picks.map { door(HUB_COUNTRY, "Nearest hub", HUB_CITY, "Nearest hub", it, 100) })
            ))
        }
        return out
    }
}
