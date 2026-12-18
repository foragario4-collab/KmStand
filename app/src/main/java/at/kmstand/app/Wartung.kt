package at.kmstand.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Wartungsplan: Fahrzeug, Intervalle (Richtwerte, änderbar), zuletzt erledigt, Verlauf.
 * Alle Daten bleiben auf dem Handy.
 */
object Wartung {

    // ---------- Vorlagen ----------

    /** Ein Wartungspunkt. km / months = 0 bedeutet: gilt nicht. Taxi-Werte nur, wo sie abweichen. */
    class Def(
        val id: String,
        val name: String,
        val km: Int,
        val months: Int,
        val taxiKm: Int = km,
        val taxiMonths: Int = months,
        /** Material und Betriebsstoffe: Bezeichnung → Angabe. */
        val parts: List<Pair<String, String>> = emptyList()
    )

    private const val TEILENUMMER_FIN = "Original Toyota – Teilenummer mit deiner Fahrgestellnummer beim Toyota-Händler prüfen"
    private const val KUEHLMITTEL = "Toyota Super Long Life Coolant (rosa) oder gleichwertiges Kühlmittel auf Ethylenglykol-Basis: silikat-, amin-, nitrit- und boratfrei, mit Langzeit-Hybrid-OAT-Technologie"

    /**
     * Toyota RAV4 2.5 Hybrid ab 2019 (A25A-FXS).
     * Intervalle: europäischer Wartungsplan (über Drittseiten), Öl laut Teilekatalog.
     * Material: Toyota-Betriebsanleitung RAV4 Hybrid, Füllmenge Öl laut Teilekatalog.
     */
    private val RAV4_HYBRID = listOf(
        Def("oil", "Inspektion & Ölwechsel", 15000, 12, 7500, 6, listOf(
            "Motoröl" to "SAE 0W-16, vollsynthetisch (ersatzweise 0W-20 – beim nächsten Wechsel wieder 0W-16)",
            "Füllmenge" to "ca. 4,5 l mit Filterwechsel – danach Ölstand am Messstab prüfen",
            "Ölfilter" to TEILENUMMER_FIN,
            "Dichtring Ölablassschraube" to "Toyota 90430-12031 – bei jedem Ölwechsel neu"
        )),
        Def("brakefluid", "Bremsflüssigkeit", 0, 24, parts = listOf(
            "Bremsflüssigkeit" to "DOT 3 (SAE J1703) oder DOT 4 (SAE J1704)",
            "Hinweis" to "Nur frisch geöffnete Flüssigkeit verwenden – sie zieht Feuchtigkeit aus der Luft"
        )),
        Def("plugs", "Zündkerzen", 90000, 72, parts = listOf(
            "Zündkerzen" to "4 × DENSO FC16HR-Q8 (Iridium)",
            "Elektrodenabstand" to "0,8 mm – bei Iridium-Kerzen nicht nachstellen"
        )),
        Def("coolant", "Kühlflüssigkeit", 160000, 120, parts = listOf(
            "Kühlmittel" to KUEHLMITTEL,
            "Wichtig" to "Nie nur Wasser einfüllen",
            "Danach" to "Erster Wechsel bei 160.000 km / 10 Jahren, dann alle 80.000 km / 5 Jahre"
        )),
        Def("invertercoolant", "Inverter-Kühlmittel", 240000, 180, parts = listOf(
            "Kühlmittel" to KUEHLMITTEL,
            "Danach" to "Erster Wechsel bei 240.000 km / 15 Jahren, dann alle 80.000 km / 5 Jahre"
        )),
        Def("brakes", "Bremsen prüfen", 15000, 0, parts = listOf(
            "Verschleißgrenze Beläge" to "1,0 mm"
        )),
        Def("gearoil", "Getriebeöl prüfen", 45000, 36, parts = listOf(
            "Getriebeöl" to "Toyota Genuine ATF WS",
            "Menge Hybridgetriebe" to "ca. 3,9 l",
            "Allrad (hinterer E-Motor)" to "ca. 1,7 l Toyota Genuine ATF WS"
        )),
        Def("airfilter", "Luftfilter", 45000, 36, parts = listOf("Luftfilter" to TEILENUMMER_FIN)),
        Def("cabinfilter", "Innenraumfilter", 45000, 36, parts = listOf("Innenraumfilter" to TEILENUMMER_FIN)),
        Def("fuelfilter", "Kraftstofffilter", 120000, 96, parts = listOf("Kraftstofffilter" to "$TEILENUMMER_FIN (inklusive Filter im Tank)")),
        Def("pickerl", "Pickerl (§57a)", 0, 12)
    )

    private val TOYOTA_HYBRID = listOf(
        Def("oil", "Inspektion & Ölwechsel", 15000, 12, 7500, 6),
        Def("brakefluid", "Bremsflüssigkeit", 0, 24),
        Def("plugs", "Zündkerzen", 60000, 48),
        Def("coolant", "Kühlflüssigkeit", 45000, 36),
        Def("brakes", "Bremsen prüfen", 15000, 0),
        Def("gearoil", "Getriebeöl prüfen", 90000, 0),
        Def("airfilter", "Luftfilter", 45000, 36),
        Def("cabinfilter", "Innenraumfilter", 45000, 36),
        Def("fuelfilter", "Kraftstofffilter", 90000, 72),
        Def("pickerl", "Pickerl (§57a)", 0, 12)
    )

    private fun vag(diesel: Boolean) = listOfNotNull(
        Def("oil", "Inspektion & Ölwechsel", 15000, 12, 7500, 6),
        Def("brakefluid", "Bremsflüssigkeit", 0, 24),
        if (diesel) null else Def("plugs", "Zündkerzen", 60000, 48),
        if (diesel) Def("timingbelt", "Zahnriemen", 210000, 0) else null,
        Def("dsg", "DSG-Getriebeöl", 60000, 0),
        Def("brakes", "Bremsen prüfen", 15000, 0),
        Def("airfilter", "Luftfilter", 60000, 36),
        Def("cabinfilter", "Innenraumfilter", 30000, 24),
        Def("pickerl", "Pickerl (§57a)", 0, 12)
    )

    private val MERCEDES = listOf(
        Def("oil", "Service A/B & Ölwechsel", 25000, 12, 15000, 12),
        Def("brakefluid", "Bremsflüssigkeit", 0, 24),
        Def("cabinfilter", "Innenraumfilter", 0, 24),
        Def("plugs", "Zündkerzen", 75000, 48),
        Def("coolant", "Kühlmittel", 200000, 120),
        Def("brakes", "Bremsen prüfen", 15000, 0),
        Def("pickerl", "Pickerl (§57a)", 0, 12)
    )

    private val GENERIC = listOf(
        Def("oil", "Inspektion & Ölwechsel", 15000, 12, 7500, 6),
        Def("brakefluid", "Bremsflüssigkeit", 0, 24),
        Def("plugs", "Zündkerzen", 60000, 48),
        Def("coolant", "Kühlflüssigkeit", 60000, 48),
        Def("brakes", "Bremsen prüfen", 15000, 0),
        Def("airfilter", "Luftfilter", 30000, 24),
        Def("cabinfilter", "Innenraumfilter", 15000, 12),
        Def("pickerl", "Pickerl (§57a)", 0, 12)
    )

    val BRANDS = listOf("Toyota", "Škoda", "VW", "Mercedes-Benz", "Hyundai", "Kia", "Ford")

    fun models(brand: String): List<String> = when (brand) {
        "Toyota" -> listOf("RAV4", "Prius", "Prius+", "Corolla", "C-HR", "Camry", "Yaris")
        "Škoda" -> listOf("Octavia", "Superb", "Kodiaq")
        "VW" -> listOf("Passat", "Touran", "Golf", "Sharan")
        "Mercedes-Benz" -> listOf("E-Klasse", "C-Klasse", "V-Klasse")
        "Hyundai" -> listOf("Ioniq", "Tucson", "i30")
        "Kia" -> listOf("Niro", "Ceed", "Sportage")
        "Ford" -> listOf("Mondeo", "Galaxy", "S-Max")
        else -> emptyList()
    }

    fun engines(brand: String): List<String> = when (brand) {
        "Toyota" -> listOf("1.8 Vollhybrid", "2.0 Vollhybrid", "2.5 Vollhybrid", "2.5 Plug-in-Hybrid")
        "Škoda", "VW" -> listOf("1.5 TSI", "2.0 TSI", "1.6 TDI", "2.0 TDI", "1.4 TSI Plug-in-Hybrid")
        "Mercedes-Benz" -> listOf("200 d", "220 d", "300 de Plug-in-Hybrid", "Benziner")
        else -> listOf("Benziner", "Diesel", "Vollhybrid")
    }

    class Vehicle(val brand: String, val model: String, val year: Int, val engine: String) {
        val title get() = "$brand $model"
        val subtitle get() = "$year · $engine"
    }

    private fun isRav4Hybrid(v: Vehicle): Boolean {
        val e = v.engine.lowercase(Locale.ROOT)
        return v.brand == "Toyota" && v.model == "RAV4" && v.year >= 2019 && e.contains("2.5") && e.contains("hybrid") && !e.contains("plug")
    }

    fun template(v: Vehicle): List<Def> {
        val e = v.engine.lowercase(Locale.ROOT)
        return when {
            isRav4Hybrid(v) -> RAV4_HYBRID
            v.brand == "Toyota" && e.contains("hybrid") -> TOYOTA_HYBRID
            v.brand == "Škoda" || v.brand == "VW" -> vag(e.contains("tdi") || e.contains("diesel"))
            v.brand == "Mercedes-Benz" -> MERCEDES
            else -> GENERIC
        }
    }

    fun templateNote(v: Vehicle): String = when {
        isRav4Hybrid(v) -> "Werte für den RAV4 Hybrid ab 2019."
        v.brand == "Toyota" && v.engine.lowercase(Locale.ROOT).contains("hybrid") -> "Richtwerte für Toyota-Hybrid."
        v.brand == "Škoda" || v.brand == "VW" -> "Richtwerte für den VW-Konzern mit festem Service."
        v.brand == "Mercedes-Benz" -> "Richtwerte für Mercedes."
        else -> "Allgemeine Richtwerte."
    }

    fun partsNote(v: Vehicle): String =
        if (isRav4Hybrid(v)) "Aus der Toyota-Betriebsanleitung (RAV4 Hybrid) und dem Teilekatalog. Teilenummern immer mit der Fahrgestellnummer prüfen – maßgeblich ist dein Serviceheft."
        else "Für dieses Fahrzeug sind noch keine geprüften Materialangaben hinterlegt. Schau ins Serviceheft oder frag deine Werkstatt."

    // ---------- Speicher ----------

    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("kmstand_wartung", Context.MODE_PRIVATE)

    fun vehicle(c: Context): Vehicle? {
        val s = prefs(c).getString("vehicle", null) ?: return null
        return try {
            val o = JSONObject(s)
            Vehicle(o.getString("brand"), o.getString("model"), o.getInt("year"), o.getString("engine"))
        } catch (e: Exception) { null }
    }

    /** Fahrzeug speichern; schon eingetragene Daten gleicher Punkte bleiben erhalten. */
    fun setVehicle(c: Context, v: Vehicle) {
        val o = JSONObject().put("brand", v.brand).put("model", v.model).put("year", v.year).put("engine", v.engine)
        prefs(c).edit().putString("vehicle", o.toString()).apply()
    }

    fun taxi(c: Context) = prefs(c).getBoolean("taxi", true)
    fun setTaxi(c: Context, v: Boolean) = prefs(c).edit().putBoolean("taxi", v).apply()

    private fun states(c: Context): JSONObject =
        try { JSONObject(prefs(c).getString("items", "{}") ?: "{}") } catch (e: Exception) { JSONObject() }

    private fun state(c: Context, id: String): JSONObject = states(c).optJSONObject(id) ?: JSONObject()

    private fun saveState(c: Context, id: String, s: JSONObject) {
        val all = states(c).put(id, s)
        prefs(c).edit().putString("items", all.toString()).apply()
    }

    // ---------- Ein Punkt mit Zustand ----------

    class Item(
        val def: Def,
        val kmInterval: Int,
        val monthInterval: Int,
        val custom: Boolean,
        val lastKm: Double,          // < 0: unbekannt
        val lastDate: LocalDate?,    // null: unbekannt
        val history: List<Pair<LocalDate, Double>>
    )

    fun items(c: Context): List<Item> {
        val v = vehicle(c) ?: return emptyList()
        val taxi = taxi(c)
        return template(v).map { d -> item(c, d, taxi) }
    }

    fun item(c: Context, id: String): Item? {
        val v = vehicle(c) ?: return null
        val d = template(v).firstOrNull { it.id == id } ?: return null
        return item(c, d, taxi(c))
    }

    private fun item(c: Context, d: Def, taxi: Boolean): Item {
        val s = state(c, d.id)
        val cKm = s.optInt("customKm", -1)
        val cMo = s.optInt("customMonths", -1)
        val custom = cKm >= 0 || cMo >= 0
        val km = if (cKm >= 0) cKm else if (taxi) d.taxiKm else d.km
        val mo = if (cMo >= 0) cMo else if (taxi) d.taxiMonths else d.months
        val lastDay = s.optLong("lastDate", Long.MIN_VALUE)
        val hist = mutableListOf<Pair<LocalDate, Double>>()
        val h = s.optJSONArray("history") ?: JSONArray()
        for (i in 0 until h.length()) {
            val e = h.optJSONObject(i) ?: continue
            hist += LocalDate.ofEpochDay(e.optLong("d")) to e.optDouble("km", -1.0)
        }
        hist.sortByDescending { it.first }
        return Item(
            d, km, mo, custom,
            s.optDouble("lastKm", -1.0),
            if (lastDay == Long.MIN_VALUE) null else LocalDate.ofEpochDay(lastDay),
            hist
        )
    }

    /** Erledigt: Datum und Km-Stand merken und in den Verlauf schreiben. km < 0 = ohne Km-Stand. */
    fun markDone(c: Context, id: String, km: Double, date: LocalDate) {
        val s = state(c, id)
        val h = s.optJSONArray("history") ?: JSONArray()
        h.put(JSONObject().put("d", date.toEpochDay()).put("km", km))
        s.put("history", h)
        val lastDay = s.optLong("lastDate", Long.MIN_VALUE)
        if (lastDay == Long.MIN_VALUE || date.toEpochDay() >= lastDay) {
            s.put("lastDate", date.toEpochDay())
            if (km >= 0) s.put("lastKm", km) else s.remove("lastKm")
        }
        saveState(c, id, s)
    }

    fun setIntervals(c: Context, id: String, km: Int, months: Int) {
        val s = state(c, id).put("customKm", max(0, km)).put("customMonths", max(0, months))
        saveState(c, id, s)
    }

    fun resetIntervals(c: Context, id: String) {
        val s = state(c, id)
        s.remove("customKm"); s.remove("customMonths")
        saveState(c, id, s)
    }

    // ---------- Berechnung ----------

    const val UNKNOWN = -1
    const val OK = 0
    const val SOON = 1
    const val OVER = 2

    class Status(
        val level: Int,
        val fraction: Float,       // 0..1 (für Balken und Ring)
        val remain: String,        // „noch 2.357 km“
        val bigValue: String,      // „2.357“
        val bigUnit: String,       // „km“
        val bigLabel: String,      // „noch“ / „drüber“
        val sub: String,           // „7.500 km / 6 Mon. · zuletzt 198.100 km“
        val due: String            // „Fällig bei … oder spätestens am …“
    )

    private val de = Locale.GERMANY
    private fun fmtKm(v: Double) = Fmt.int.format(v.roundToInt())
    private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", de)
    private val longDate = DateTimeFormatter.ofPattern("d. MMMM yyyy", de)

    fun intervalText(km: Int, months: Int): String {
        val m = when {
            months <= 0 -> ""
            months % 12 == 0 -> "${months / 12} J."
            else -> "$months Mon."
        }
        return when {
            km > 0 && months > 0 -> "${fmtKm(km.toDouble())} km / $m"
            km > 0 -> "Alle ${fmtKm(km.toDouble())} km"
            months == 12 -> "Jährlich"
            months > 0 && months % 12 == 0 -> "Alle ${months / 12} Jahre"
            months > 0 -> "Alle $months Monate"
            else -> "Kein Intervall"
        }
    }

    fun intervalKmText(km: Int) = if (km > 0) "${fmtKm(km.toDouble())} km" else "aus"
    fun intervalMonthText(m: Int) = when {
        m <= 0 -> "aus"
        m == 1 -> "1 Monat"
        else -> "$m Monate"
    }

    fun lastText(it: Item): String {
        val parts = mutableListOf<String>()
        if (it.lastKm >= 0) parts += "${fmtKm(it.lastKm)} km"
        if (it.lastDate != null) parts += it.lastDate.format(DateTimeFormatter.ofPattern("dd.MM.yyyy", de))
        return if (parts.isEmpty()) "Noch nicht eingetragen" else parts.joinToString(" · ")
    }

    fun status(it: Item, odoKm: Double, today: LocalDate = LocalDate.now()): Status {
        val iv = intervalText(it.kmInterval, it.monthInterval)
        val known = it.lastKm >= 0 || it.lastDate != null
        if (!known || (it.kmInterval <= 0 && it.monthInterval <= 0)) {
            return Status(UNKNOWN, 0f, "Eintragen", "–", "", "", "$iv · noch nicht eingetragen",
                "Trag ein, wann das zuletzt gemacht wurde.")
        }

        var kmFrac = -1.0; var kmLeft = 0.0; var dueKm = -1.0
        if (it.kmInterval > 0 && it.lastKm >= 0) {
            dueKm = it.lastKm + it.kmInterval
            kmLeft = dueKm - odoKm
            kmFrac = (odoKm - it.lastKm) / it.kmInterval
        }
        var dateFrac = -1.0; var daysLeft = 0L; var dueDate: LocalDate? = null
        if (it.monthInterval > 0 && it.lastDate != null) {
            dueDate = it.lastDate.plusMonths(it.monthInterval.toLong())
            daysLeft = ChronoUnit.DAYS.between(today, dueDate)
            val total = max(1L, ChronoUnit.DAYS.between(it.lastDate, dueDate))
            dateFrac = (total - daysLeft).toDouble() / total
        }

        val byKm = kmFrac >= dateFrac
        val frac = max(kmFrac, dateFrac)
        val over = (kmFrac >= 0 && kmLeft < 0) || (dateFrac >= 0 && daysLeft < 0)
        val soon = frac >= 0.85 || (kmFrac >= 0 && kmLeft <= 3000) || (dateFrac >= 0 && daysLeft <= 92)
        val level = when { over -> OVER; soon -> SOON; else -> OK }

        val remain: String; val bigValue: String; val bigUnit: String; val bigLabel: String
        if (byKm) {
            bigUnit = "km"
            bigValue = fmtKm(abs(kmLeft))
            if (kmLeft < 0) { remain = "$bigValue km drüber"; bigLabel = "drüber" }
            else { remain = "noch $bigValue km"; bigLabel = "noch" }
        } else {
            val d = abs(daysLeft)
            if (d <= 60) {
                bigValue = d.toString(); bigUnit = if (d == 1L) "Tag" else "Tage"
            } else {
                val months = (d / 30.4).roundToInt()
                bigValue = months.toString(); bigUnit = if (months == 1) "Monat" else "Monate"
            }
            if (daysLeft < 0) { remain = "$bigValue $bigUnit drüber"; bigLabel = "drüber" }
            else { remain = "noch $bigValue $bigUnit"; bigLabel = "noch" }
        }

        val lastPart = when {
            it.lastKm >= 0 && it.kmInterval > 0 -> "zuletzt ${fmtKm(it.lastKm)} km"
            it.lastDate != null && dueDate != null && it.kmInterval <= 0 && it.monthInterval == 12 ->
                "fällig im ${dueDate.format(monthYear)}"
            it.lastDate != null -> "zuletzt ${it.lastDate.format(monthYear)}"
            else -> "zuletzt ${fmtKm(it.lastKm)} km"
        }

        val dueParts = mutableListOf<String>()
        if (dueKm >= 0) dueParts += "Fällig bei ${fmtKm(dueKm)} km"
        if (dueDate != null) dueParts += if (dueParts.isEmpty()) "Fällig am ${dueDate.format(longDate)}"
                                         else "oder spätestens am ${dueDate.format(longDate)}"

        return Status(level, frac.coerceIn(0.0, 1.0).toFloat(), remain, bigValue, bigUnit, bigLabel,
            "$iv · $lastPart", dueParts.joinToString("\n"))
    }

    /** Für die Startseite: „1 überfällig · 3 bald fällig“. */
    fun summary(c: Context): String {
        val v = vehicle(c) ?: return "Fahrzeug wählen und Wartungsplan laden"
        val odo = Store.odoM(c) / 1000.0
        val st = items(c).map { status(it, odo) }
        val over = st.count { it.level == OVER }
        val soon = st.count { it.level == SOON }
        val open = st.count { it.level == UNKNOWN }
        val parts = mutableListOf<String>()
        if (over > 0) parts += "$over überfällig"
        if (soon > 0) parts += "$soon bald fällig"
        if (parts.isEmpty() && open > 0) parts += "$open noch eintragen"
        if (parts.isEmpty()) parts += "Alles im grünen Bereich"
        return "${v.title} · " + parts.joinToString(" · ")
    }
}
