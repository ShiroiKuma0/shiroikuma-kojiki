/*
 * Fork (白い熊 考直): where a WireGuard profile's server stands, and how far that is from here.
 */
package com.celzero.bravedns.service

import android.content.Context
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * For "Nearest first" in the order dialog (白い熊, 2026-12-08: in Indonesia, measure the closest
 * country first, then the next, and stop when enough is seen — not the whole world).
 *
 * A profile's place is read from its name the way IVPN names its servers ("cz-pra-cz1" → Praha);
 * a name that says nothing has no place and is measured last. "Here" is a country: the one of the
 * phone's time zone unless one was chosen by hand (prefs "kojiki_wg_geo"). No location permission,
 * nothing is asked of the network.
 */
object KojikiWgGeo {
    private const val PREFS = "kojiki_wg_geo"
    private const val KEY_ORIGIN = "origin"

    class Place(val label: String, val lat: Double, val lon: Double)

    // "<country>-<city code>" of a profile name → the server's city
    private val cities: Map<String, Pair<Double, Double>> =
        mapOf(
            "ar-bue" to (-34.60 to -58.38), "at-vie" to (48.21 to 16.37), "au-syd" to (-33.87 to 151.21),
            "be-bru" to (50.85 to 4.35), "bg-sof" to (42.70 to 23.32), "br-fra" to (-20.54 to -47.40),
            "ca-mon" to (45.50 to -73.57), "ca-tor" to (43.65 to -79.38), "ca-van" to (49.28 to -123.12),
            "ch-zur" to (47.37 to 8.54), "cz-pra" to (50.08 to 14.44), "de-fra" to (50.11 to 8.68),
            "dk-cop" to (55.68 to 12.57), "es-mad" to (40.42 to -3.70), "fi-hel" to (60.17 to 24.94),
            "fr-par" to (48.86 to 2.35), "gb-lon" to (51.51 to -0.13), "gb-man" to (53.48 to -2.24),
            "gr-ath" to (37.98 to 23.73), "hk-hon" to (22.32 to 114.17), "hr-zag" to (45.81 to 15.98),
            "hu-bud" to (47.50 to 19.04), "ie-dub" to (53.35 to -6.26), "il-hol" to (32.01 to 34.78),
            "is-rey" to (64.15 to -21.94), "it-mil" to (45.46 to 9.19), "jp-tok" to (35.68 to 139.69),
            "lu-lux" to (49.61 to 6.13), "mx-que" to (20.59 to -100.39), "my-kua" to (3.14 to 101.69),
            "nl-ams" to (52.37 to 4.90), "no-osl" to (59.91 to 10.75), "nz-auc" to (-36.85 to 174.76),
            "pe-lim" to (-12.05 to -77.04), "pl-war" to (52.23 to 21.01), "pt-lis" to (38.72 to -9.14),
            "ro-buc" to (44.43 to 26.10), "rs-bel" to (44.79 to 20.45), "se-sto" to (59.33 to 18.07),
            "sg-sin" to (1.35 to 103.82), "sk-bra" to (48.15 to 17.11), "tw-tai" to (25.03 to 121.57),
            "ua-kyi" to (50.45 to 30.52), "us-ash" to (39.04 to -77.49), "us-atl" to (33.75 to -84.39),
            "us-bos" to (42.36 to -71.06), "us-chi" to (41.88 to -87.63), "us-dal" to (32.78 to -96.80),
            "us-den" to (39.74 to -104.99), "us-las" to (36.17 to -115.14), "us-los" to (34.05 to -118.24),
            "us-mia" to (25.76 to -80.19), "us-new" to (40.71 to -74.01), "us-pho" to (33.45 to -112.07),
            "us-sal" to (40.76 to -111.89), "us-san" to (37.34 to -121.89), "us-sea" to (47.61 to -122.33),
            "us-sec" to (40.79 to -74.06), "za-joh" to (-26.20 to 28.05)
        )

    // a country one can be in: ISO code → label and a point in it (the capital or the main city)
    private val countries: Map<String, Place> =
        linkedMapOf(
            "AE" to Place("AE アラブ首長国連邦", 25.20, 55.27), "AR" to Place("AR アルゼンチン", -34.60, -58.38),
            "AT" to Place("AT オーストリア", 48.21, 16.37), "AU" to Place("AU オーストラリア", -33.87, 151.21),
            "BD" to Place("BD バングラデシュ", 23.81, 90.41), "BE" to Place("BE ベルギー", 50.85, 4.35),
            "BG" to Place("BG ブルガリア", 42.70, 23.32), "BR" to Place("BR ブラジル", -23.55, -46.63),
            "CA" to Place("CA カナダ", 43.65, -79.38), "CH" to Place("CH スイス", 47.37, 8.54),
            "CL" to Place("CL チリ", -33.45, -70.67), "CN" to Place("CN 中国", 39.90, 116.40),
            "CO" to Place("CO コロンビア", 4.71, -74.07), "CY" to Place("CY キプロス", 35.17, 33.36),
            "CZ" to Place("CZ チェコ", 50.08, 14.44), "DE" to Place("DE ドイツ", 50.11, 8.68),
            "DK" to Place("DK デンマーク", 55.68, 12.57), "EE" to Place("EE エストニア", 59.44, 24.75),
            "EG" to Place("EG エジプト", 30.04, 31.24), "ES" to Place("ES スペイン", 40.42, -3.70),
            "FI" to Place("FI フィンランド", 60.17, 24.94), "FR" to Place("FR フランス", 48.86, 2.35),
            "GB" to Place("GB 英国", 51.51, -0.13), "GE" to Place("GE ジョージア", 41.72, 44.79),
            "GR" to Place("GR ギリシャ", 37.98, 23.73), "HK" to Place("HK 香港", 22.32, 114.17),
            "HR" to Place("HR クロアチア", 45.81, 15.98), "HU" to Place("HU ハンガリー", 47.50, 19.04),
            "ID" to Place("ID インドネシア", -6.21, 106.85), "IE" to Place("IE アイルランド", 53.35, -6.26),
            "IL" to Place("IL イスラエル", 32.07, 34.78), "IN" to Place("IN インド", 19.08, 72.88),
            "IS" to Place("IS アイスランド", 64.15, -21.94), "IT" to Place("IT イタリア", 45.46, 9.19),
            "JP" to Place("JP 日本", 35.68, 139.69), "KE" to Place("KE ケニア", -1.29, 36.82),
            "KH" to Place("KH カンボジア", 11.56, 104.92), "KR" to Place("KR 韓国", 37.57, 126.98),
            "KZ" to Place("KZ カザフスタン", 43.24, 76.89), "LA" to Place("LA ラオス", 17.97, 102.63),
            "LK" to Place("LK スリランカ", 6.93, 79.86), "LT" to Place("LT リトアニア", 54.69, 25.28),
            "LU" to Place("LU ルクセンブルク", 49.61, 6.13), "LV" to Place("LV ラトビア", 56.95, 24.11),
            "MA" to Place("MA モロッコ", 33.57, -7.59), "MM" to Place("MM ミャンマー", 16.84, 96.17),
            "MT" to Place("MT マルタ", 35.90, 14.51), "MX" to Place("MX メキシコ", 19.43, -99.13),
            "MY" to Place("MY マレーシア", 3.14, 101.69), "NG" to Place("NG ナイジェリア", 6.52, 3.38),
            "NL" to Place("NL オランダ", 52.37, 4.90), "NO" to Place("NO ノルウェー", 59.91, 10.75),
            "NP" to Place("NP ネパール", 27.72, 85.32), "NZ" to Place("NZ ニュージーランド", -36.85, 174.76),
            "PE" to Place("PE ペルー", -12.05, -77.04), "PH" to Place("PH フィリピン", 14.60, 120.98),
            "PK" to Place("PK パキスタン", 24.86, 67.01), "PL" to Place("PL ポーランド", 52.23, 21.01),
            "PT" to Place("PT ポルトガル", 38.72, -9.14), "QA" to Place("QA カタール", 25.29, 51.53),
            "RO" to Place("RO ルーマニア", 44.43, 26.10), "RS" to Place("RS セルビア", 44.79, 20.45),
            "RU" to Place("RU ロシア", 55.76, 37.62), "SA" to Place("SA サウジアラビア", 24.71, 46.68),
            "SE" to Place("SE スウェーデン", 59.33, 18.07), "SG" to Place("SG シンガポール", 1.35, 103.82),
            "SI" to Place("SI スロベニア", 46.06, 14.51), "SK" to Place("SK スロバキア", 48.15, 17.11),
            "TH" to Place("TH タイ", 13.76, 100.50), "TR" to Place("TR トルコ", 41.01, 28.98),
            "TW" to Place("TW 台湾", 25.03, 121.57), "UA" to Place("UA ウクライナ", 50.45, 30.52),
            "US" to Place("US 米国", 40.71, -74.01), "VN" to Place("VN ベトナム", 10.82, 106.63),
            "ZA" to Place("ZA 南アフリカ", -26.20, 28.05)
        )

    // a time zone that says more than its country: a large country's far side
    private val zones: Map<String, Pair<Double, Double>> =
        mapOf(
            "Asia/Makassar" to (-8.65 to 115.22), "Asia/Jayapura" to (-2.53 to 140.72),
            "Asia/Pontianak" to (-0.03 to 109.34),
            "America/Chicago" to (41.88 to -87.63), "America/Denver" to (39.74 to -104.99),
            "America/Phoenix" to (33.45 to -112.07), "America/Los_Angeles" to (34.05 to -118.24),
            "America/Anchorage" to (61.22 to -149.90), "Pacific/Honolulu" to (21.31 to -157.86),
            "America/Vancouver" to (49.28 to -123.12), "America/Edmonton" to (53.55 to -113.49),
            "America/Winnipeg" to (49.90 to -97.14), "America/Halifax" to (44.65 to -63.58),
            "Australia/Perth" to (-31.95 to 115.86), "Australia/Adelaide" to (-34.93 to 138.60),
            "Australia/Brisbane" to (-27.47 to 153.03), "Australia/Melbourne" to (-37.81 to 144.96),
            "Asia/Novosibirsk" to (55.03 to 82.92), "Asia/Vladivostok" to (43.12 to 131.89),
            "Asia/Yekaterinburg" to (56.84 to 60.61), "America/Manaus" to (-3.12 to -60.02)
        )

    private val named = Regex("^([a-z]{2})-([a-z]{3})-.+$")

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The country chosen by hand, or null while the time zone decides. */
    fun chosen(context: Context): String? = prefs(context).getString(KEY_ORIGIN, null)?.takeIf { countries.containsKey(it) }

    fun choose(context: Context, code: String?) {
        prefs(context).edit().apply { if (code == null) remove(KEY_ORIGIN) else putString(KEY_ORIGIN, code) }.apply()
    }

    private fun zoneCountry(): String? =
        try {
            android.icu.util.TimeZone.getRegion(java.util.TimeZone.getDefault().id)?.uppercase()
        } catch (_: Exception) {
            null
        }

    // ---- where the network says we are ---------------------------------------------------------

    /** What the last lookup of the network's own address answered. */
    class Seen(val cc: String, val country: String, val city: String, val lat: Double, val lon: Double, val atMs: Long)

    private const val LOOKUP_URL = "https://api.ivpn.net/v4/geo-lookup"

    fun seen(context: Context): Seen? {
        val p = prefs(context)
        val cc = p.getString("net_cc", null) ?: return null
        return Seen(
            cc, p.getString("net_country", "").orEmpty(), p.getString("net_city", "").orEmpty(),
            p.getFloat("net_lat", 0f).toDouble(), p.getFloat("net_lon", 0f).toDouble(), p.getLong("net_at", 0L))
    }

    /** "Banjar Badung, Indonesia" from the lookup, else the label of [origin]; "" when unknown. */
    fun originText(context: Context): String {
        if (chosen(context) == null) {
            seen(context)?.let { s ->
                val country = countries[s.cc]?.label ?: s.country
                return if (s.city.isNotEmpty()) "${s.city}, $country" else country
            }
        }
        return origin(context)?.label.orEmpty()
    }

    /**
     * Ask IVPN's geo lookup where the network's own address is (白い熊, 2026-12-13: the phone
     * carries no SIM, so after a flight its time zone does not move by itself, and a GPS fix
     * indoors is slow or fails). The request is made on the app's own socket, which leaves
     * outside the tunnel, so the answer is about the line and not about a profile; an answer
     * that says "an IVPN server" is thrown away. One small request; the service sees the
     * address, as the network's operator does. Blocking — call it off the main thread.
     * Returns null when a place was stored, else why not.
     */
    fun lookup(context: Context): String? {
        var c: java.net.HttpURLConnection? = null
        return try {
            c = java.net.URL(LOOKUP_URL).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = 6000
            c.readTimeout = 6000
            c.setRequestProperty("User-Agent", "curl/8")
            if (c.responseCode != 200) return "http ${c.responseCode}"
            val o = org.json.JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            if (o.optBoolean("isIvpnServer", false)) return "the answer is about an IVPN server"
            val cc = o.optString("country_code").uppercase()
            if (cc.length != 2 || !o.has("latitude") || !o.has("longitude")) return "no place in the answer"
            prefs(context).edit()
                .putString("net_cc", cc)
                .putString("net_country", o.optString("country"))
                .putString("net_city", o.optString("city"))
                .putFloat("net_lat", o.optDouble("latitude").toFloat())
                .putFloat("net_lon", o.optDouble("longitude").toFloat())
                .putLong("net_at", System.currentTimeMillis())
                .apply()
            null
        } catch (e: Exception) {
            "${e.javaClass.simpleName}: ${e.message.orEmpty()}".take(120)
        } finally {
            c?.disconnect()
        }
    }

    /**
     * Where "here" is: its label and point. A country chosen by hand first; then what the network
     * said ([lookup], with its own coordinates); then the country of the time zone. Null when
     * none of them says.
     */
    fun origin(context: Context): Place? {
        chosen(context)?.let { return countries[it] }
        seen(context)?.let { s -> return Place(countries[s.cc]?.label ?: s.country.ifEmpty { s.cc }, s.lat, s.lon) }
        val c = countries[zoneCountry() ?: return null] ?: return null
        val z = zones[java.util.TimeZone.getDefault().id] ?: return c
        return Place(c.label, z.first, z.second)
    }

    /** Every country one can choose, as (code, label), by label. */
    fun choices(): List<Pair<String, String>> = countries.map { it.key to it.value.label }.sortedBy { it.second }

    /** Kilometres from [from] to the server of the profile named [profileName]; null = unknown. */
    fun km(from: Place, profileName: String): Double? {
        val m = named.matchEntire(profileName.lowercase()) ?: return null
        val at =
            cities["${m.groupValues[1]}-${m.groupValues[2]}"]
                ?: countries[m.groupValues[1].uppercase()]?.let { it.lat to it.lon }
                ?: return null
        return haversine(from.lat, from.lon, at.first, at.second)
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val a =
            sin((p2 - p1) / 2).pow(2) + cos(p1) * cos(p2) * sin(Math.toRadians(lon2 - lon1) / 2).pow(2)
        return 2 * 6371.0 * asin(sqrt(a))
    }
}
