/*
 * Fork (白い熊 考直): the one-time arrangement of the WireGuard profiles into groups.
 */
package com.celzero.bravedns.service

import android.content.Context
import com.celzero.bravedns.customui.KojikiDiag
import com.celzero.bravedns.database.WgConfigFiles

/**
 * Once, on the first opening of the WireGuard page that has profiles (白い熊, 2026-12-08):
 *
 *  - "Finaltek" takes the hub's profile, renamed "SSH hub"; the old name stays known to the
 *    intents (KojikiWgTree.aliasId), so a task that still says it keeps working.
 *  - "IVPN" takes every profile named the way IVPN names its servers ("cz-pra-cz1"): continent ›
 *    country › city. A country with one city has no city level: its row reads "CZ チェコ · Praha".
 *    City names are the local ones where the script is Japanese, Cyrillic or Latin, English otherwise.
 *
 * After that the tree is 白い熊's: nothing is filed automatically, a new import lands at the end.
 */
object KojikiWgArrange {
    private const val FLAG = "wg_tree_once_081"

    private class Country(val continent: String, val label: String)

    private val continents = listOf("欧州", "北米", "南米", "アジア", "中東", "大洋州", "アフリカ")

    private val countries: Map<String, Country> =
        mapOf(
            "at" to Country("欧州", "AT オーストリア"), "be" to Country("欧州", "BE ベルギー"),
            "bg" to Country("欧州", "BG ブルガリア"), "ch" to Country("欧州", "CH スイス"),
            "cz" to Country("欧州", "CZ チェコ"), "de" to Country("欧州", "DE ドイツ"),
            "dk" to Country("欧州", "DK デンマーク"), "es" to Country("欧州", "ES スペイン"),
            "fi" to Country("欧州", "FI フィンランド"), "fr" to Country("欧州", "FR フランス"),
            "gb" to Country("欧州", "GB 英国"), "gr" to Country("欧州", "GR ギリシャ"),
            "hr" to Country("欧州", "HR クロアチア"), "hu" to Country("欧州", "HU ハンガリー"),
            "ie" to Country("欧州", "IE アイルランド"), "is" to Country("欧州", "IS アイスランド"),
            "it" to Country("欧州", "IT イタリア"), "lu" to Country("欧州", "LU ルクセンブルク"),
            "nl" to Country("欧州", "NL オランダ"), "no" to Country("欧州", "NO ノルウェー"),
            "pl" to Country("欧州", "PL ポーランド"), "pt" to Country("欧州", "PT ポルトガル"),
            "ro" to Country("欧州", "RO ルーマニア"), "rs" to Country("欧州", "RS セルビア"),
            "se" to Country("欧州", "SE スウェーデン"), "sk" to Country("欧州", "SK スロバキア"),
            "ua" to Country("欧州", "UA ウクライナ"),
            "ca" to Country("北米", "CA カナダ"), "us" to Country("北米", "US 米国"),
            "mx" to Country("北米", "MX メキシコ"),
            "ar" to Country("南米", "AR アルゼンチン"), "br" to Country("南米", "BR ブラジル"),
            "pe" to Country("南米", "PE ペルー"),
            "hk" to Country("アジア", "HK 香港"), "jp" to Country("アジア", "JP 日本"),
            "my" to Country("アジア", "MY マレーシア"), "sg" to Country("アジア", "SG シンガポール"),
            "tw" to Country("アジア", "TW 台湾"),
            "il" to Country("中東", "IL イスラエル"),
            "au" to Country("大洋州", "AU オーストラリア"), "nz" to Country("大洋州", "NZ ニュージーランド"),
            "za" to Country("アフリカ", "ZA 南アフリカ")
        )

    // "<country>-<city code>" → the city's name
    private val cities: Map<String, String> =
        mapOf(
            "ar-bue" to "Buenos Aires", "at-vie" to "Wien", "au-syd" to "Sydney", "be-bru" to "Bruxelles",
            "bg-sof" to "София", "br-fra" to "Franca", "ca-mon" to "Montréal", "ca-tor" to "Toronto",
            "ca-van" to "Vancouver", "ch-zur" to "Zürich", "cz-pra" to "Praha",
            "de-fra" to "Frankfurt am Main", "dk-cop" to "København", "es-mad" to "Madrid",
            "fi-hel" to "Helsinki", "fr-par" to "Paris", "gb-lon" to "London", "gb-man" to "Manchester",
            "gr-ath" to "Athens", "hk-hon" to "Hong Kong", "hr-zag" to "Zagreb", "hu-bud" to "Budapest",
            "ie-dub" to "Dublin", "il-hol" to "Holon", "is-rey" to "Reykjavík", "it-mil" to "Milano",
            "jp-tok" to "東京", "lu-lux" to "Luxembourg", "mx-que" to "Querétaro",
            "my-kua" to "Kuala Lumpur", "nl-ams" to "Amsterdam", "no-osl" to "Oslo", "nz-auc" to "Auckland",
            "pe-lim" to "Lima", "pl-war" to "Warszawa", "pt-lis" to "Lisboa", "ro-buc" to "București",
            "rs-bel" to "Београд", "se-sto" to "Stockholm", "sg-sin" to "Singapore",
            "sk-bra" to "Bratislava", "tw-tai" to "Taipei", "ua-kyi" to "Київ",
            "us-ash" to "Ashburn", "us-atl" to "Atlanta", "us-bos" to "Boston", "us-chi" to "Chicago",
            "us-dal" to "Dallas", "us-den" to "Denver", "us-las" to "Las Vegas", "us-los" to "Los Angeles",
            "us-mia" to "Miami", "us-new" to "New York", "us-pho" to "Phoenix",
            "us-sal" to "Salt Lake City", "us-san" to "San Jose", "us-sea" to "Seattle",
            "us-sec" to "Secaucus", "za-joh" to "Johannesburg"
        )

    private val ivpnName = Regex("^([a-z]{2})-([a-z]{3})-.+$")

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("kojiki_migrations", Context.MODE_PRIVATE)

    fun pending(context: Context): Boolean = !prefs(context).getBoolean(FLAG, false)

    /** Returns true when it arranged something. Call off the main thread. */
    suspend fun once(context: Context, configs: List<WgConfigFiles>): Boolean {
        if (!pending(context) || configs.isEmpty()) return false
        prefs(context).edit().putBoolean(FLAG, true).apply()
        // only a tree nobody has touched yet
        if (!KojikiWgTree.isEmpty(context)) return false
        var filed = 0

        // ---- Finaltek ----
        val hub = configs.filter { it.name.contains("finaltek", ignoreCase = true) }
        if (hub.isNotEmpty()) {
            val g = KojikiWgTree.newGroup(context, KojikiWgTree.ROOT, "Finaltek")
            KojikiWgTree.moveProfiles(context, hub.map { it.id }, g)
            filed += hub.size
            val one = hub.firstOrNull { it.name.startsWith("wg96", ignoreCase = true) } ?: hub.singleOrNull()
            if (one != null) {
                try {
                    val cfg = WireguardManager.getConfigById(one.id)
                    val wgInterface = cfg?.getInterface()
                    if (wgInterface != null) {
                        KojikiWgTree.addAlias(context, one.name, one.id)
                        WireguardManager.addOrUpdateInterface(one.id, "SSH hub", wgInterface)
                        trace("profile '${one.name}' (wg${one.id}) renamed 'SSH hub'; the old name still works in intents")
                    }
                } catch (e: Exception) {
                    trace("profile '${one.name}' NOT renamed — ${e.message}")
                }
            }
        }

        // ---- IVPN ----
        class Hit(val cfg: WgConfigFiles, val cc: String, val cityKey: String)
        val hits = configs.mapNotNull { c ->
            val m = ivpnName.matchEntire(c.name.lowercase()) ?: return@mapNotNull null
            val cc = m.groupValues[1]
            if (!countries.containsKey(cc)) return@mapNotNull null
            Hit(c, cc, "$cc-${m.groupValues[2]}")
        }
        if (hits.isNotEmpty()) {
            val ivpn = KojikiWgTree.newGroup(context, KojikiWgTree.ROOT, "IVPN")
            for (continent in continents) {
                val inContinent = hits.filter { countries[it.cc]?.continent == continent }
                if (inContinent.isEmpty()) continue
                val cg = KojikiWgTree.newGroup(context, ivpn, continent)
                for (cc in inContinent.map { it.cc }.distinct().sortedBy { countries[it]?.label }) {
                    val country = countries[cc] ?: continue
                    val inCountry = inContinent.filter { it.cc == cc }
                    val cityKeys = inCountry.map { it.cityKey }.distinct().sortedBy { cityName(it) }
                    if (cityKeys.size == 1) {
                        val g = KojikiWgTree.newGroup(context, cg, "${country.label} · ${cityName(cityKeys[0])}")
                        KojikiWgTree.moveProfiles(context, inCountry.sortedBy { it.cfg.name }.map { it.cfg.id }, g)
                    } else {
                        val g = KojikiWgTree.newGroup(context, cg, country.label)
                        for (key in cityKeys) {
                            val city = KojikiWgTree.newGroup(context, g, cityName(key))
                            KojikiWgTree.moveProfiles(
                                context, inCountry.filter { it.cityKey == key }.sortedBy { it.cfg.name }.map { it.cfg.id }, city)
                        }
                    }
                    filed += inCountry.size
                }
            }
        }
        trace("profiles arranged once: $filed of ${configs.size} filed into groups")
        return filed > 0
    }

    private fun cityName(key: String): String = cities[key] ?: key.substringAfter('-').replaceFirstChar { it.uppercase() }

    private fun trace(line: String) = KojikiDiag.log(KojikiDiag.Group.VPN, "wireguard tree: $line")
}
