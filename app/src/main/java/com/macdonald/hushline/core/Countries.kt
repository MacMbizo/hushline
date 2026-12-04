package com.macdonald.hushline.core

import java.util.Locale

/** [code] includes the plus sign, such as `+213`. */
data class Country(val name: String, val code: String)

object Countries {
    /** ISO region followed by its calling code. Where a code is shared, the main user comes first. */
    private const val TABLE =
        "AF93 AL355 DZ213 AS1684 AD376 AO244 AI1264 AG1268 AR54 AM374 AW297 AC247 AU61 AT43 AZ994 BS1242 BH973 BD880 " +
            "BB1246 BY375 BE32 BZ501 BJ229 BM1441 BT975 BO591 BA387 BW267 BR55 IO246 VG1284 BN673 BG359 BF226 BI257 " +
            "KH855 CM237 US1 CA1 CV238 KY1345 CF236 TD235 CL56 CN86 CO57 KM269 CG242 CD243 CK682 CR506 CI225 HR385 " +
            "CU53 CW599 BQ599 CY357 CZ420 DK45 DJ253 DM1767 DO1809 DO1829 DO1849 EC593 EG20 SV503 GQ240 ER291 EE372 " +
            "SZ268 ET251 FK500 FO298 FJ679 FI358 FR33 GF594 PF689 GA241 GM220 GE995 DE49 GH233 GI350 GR30 GL299 " +
            "GD1473 GP590 GU1671 GT502 GN224 GW245 GY592 HT509 HN504 HK852 HU36 IS354 IN91 ID62 IR98 IQ964 IE353 " +
            "IL972 IT39 JM1876 JM1658 JP81 JO962 RU7 KZ7 KE254 KI686 XK383 KW965 KG996 LA856 LV371 LB961 LS266 LR231 " +
            "LY218 LI423 LT370 LU352 MO853 MG261 MW265 MY60 MV960 ML223 MT356 MH692 MQ596 MR222 MU230 MX52 FM691 " +
            "MD373 MC377 MN976 ME382 MS1664 MA212 MZ258 MM95 NA264 NR674 NP977 NL31 NC687 NZ64 NI505 NE227 NG234 " +
            "NU683 NF672 KP850 MK389 MP1670 NO47 OM968 PK92 PW680 PS970 PA507 PG675 PY595 PE51 PH63 PL48 PT351 " +
            "PR1787 PR1939 QA974 RE262 YT262 RO40 RW250 SH290 KN1869 LC1758 PM508 VC1784 WS685 SM378 ST239 SA966 " +
            "SN221 RS381 SC248 SL232 SG65 SX1721 SK421 SI386 SB677 SO252 ZA27 KR82 SS211 ES34 LK94 SD249 SR597 SE46 " +
            "CH41 SY963 TW886 TJ992 TZ255 TH66 TL670 TG228 TK690 TO676 TT1868 TN216 TR90 TM993 TC1649 TV688 UG256 " +
            "UA380 AE971 GB44 UY598 UZ998 VU678 VE58 VN84 VI1340 WF681 YE967 ZM260 ZW263"

    /** Not countries, but real codes that missed-call scams are known to use. */
    private val NETWORKS = listOf("+870", "+881", "+882", "+883").map { Country("Satellite and global networks", it) }

    private val byTableOrder: List<Country> by lazy {
        TABLE.split(' ').map { entry ->
            val region = Locale.Builder().setRegion(entry.take(2)).build()
            Country(region.displayCountry, "+" + entry.drop(2))
        } + NETWORKS
    }

    val all: List<Country> by lazy { byTableOrder.sortedWith(compareBy({ it.name }, { it.code })) }

    private val byCode: Map<String, List<Country>> by lazy { byTableOrder.groupBy { it.code } }

    /** The calling code that [number] starts with. The longest wins: `+1876...` is Jamaica, not the United States. */
    fun codeFor(number: String): String? =
        (minOf(number.length, 5) downTo 2).map { number.take(it) }.firstOrNull { it in byCode }

    /** Who uses the calling code that [number] starts with, or null if no calling code matches. */
    fun nameFor(number: String): String? =
        codeFor(number)?.let(byCode::get)?.joinToString(" / ") { it.name }

    fun isCode(code: String): Boolean = code in byCode

    /** False for satellite and global networks, which nobody can live in. */
    fun canBeHome(country: Country): Boolean = country !in NETWORKS

    fun search(query: String): List<Country> {
        val text = query.trim()
        val digits = text.removePrefix("+").removePrefix("00")
        return when {
            text.isEmpty() -> all
            digits.isNotEmpty() && digits.all(Char::isDigit) -> all.filter { it.code.startsWith("+$digits") }
            else -> all.filter { it.name.contains(text, ignoreCase = true) }
        }
    }
}
