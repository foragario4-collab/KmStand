package at.kmstand.app

import android.app.DatePickerDialog
import android.os.Bundle
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/** Detail eines Wartungspunkts: Ring, Fälligkeit, Intervalle, „Erledigt“, Verlauf. */
class WartungDetailActivity : AppCompatActivity() {

    private lateinit var id: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_wartung_detail)
        id = intent.getStringExtra("id") ?: run { finish(); return }

        findViewById<View>(R.id.navBack).setOnClickListener { finish() }
        findViewById<View>(R.id.dDone).setOnClickListener {
            val item = Wartung.item(this, id) ?: return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("${item.def.name} erledigt?")
                .setMessage("Wird mit heutigem Datum bei ${odoText()} eingetragen.")
                .setNegativeButton("Abbrechen", null)
                .setPositiveButton("Eintragen") { _, _ ->
                    Wartung.markDone(this, id, odoKm(), LocalDate.now())
                    render()
                }
                .show()
        }
        findViewById<View>(R.id.dReset).setOnClickListener {
            Wartung.resetIntervals(this, id)
            render()
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun color(res: Int) = ContextCompat.getColor(this, res)
    private fun odoKm() = floor(Store.odoM(this) / 100.0) / 10.0
    private fun odoText() = "${Fmt.int.format(floor(odoKm()).toLong())} km"
    private val dateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMANY)

    private fun render() {
        val item = Wartung.item(this, id) ?: run { finish(); return }
        val st = Wartung.status(item, odoKm())

        findViewById<TextView>(R.id.dTitle).text = item.def.name

        val c = when (st.level) {
            Wartung.OVER -> color(R.color.danger)
            Wartung.SOON -> color(R.color.warn)
            Wartung.OK -> color(R.color.go)
            else -> color(R.color.faint)
        }
        findViewById<RingView>(R.id.dRing).set(st.fraction, c)
        findViewById<TextView>(R.id.dLabel).apply {
            text = st.bigLabel
            visibility = if (st.bigLabel.isEmpty()) View.GONE else View.VISIBLE
        }
        findViewById<TextView>(R.id.dValue).apply {
            text = st.bigValue
            setTextColor(if (st.level == Wartung.OVER) c else color(R.color.ink))
        }
        findViewById<TextView>(R.id.dUnit).apply {
            text = st.bigUnit
            visibility = if (st.bigUnit.isEmpty()) View.GONE else View.VISIBLE
        }

        val (pillText, pillBg) = when (st.level) {
            Wartung.OVER -> "Überfällig" to R.drawable.bg_chip_danger
            Wartung.SOON -> "Bald fällig" to R.drawable.bg_chip_pause
            Wartung.OK -> "Passt" to R.drawable.bg_chip_live
            else -> "Noch nicht eingetragen" to R.drawable.bg_chip
        }
        findViewById<TextView>(R.id.dPill).apply {
            text = "●  $pillText"
            setBackgroundResource(pillBg)
            setTextColor(c)
        }
        findViewById<TextView>(R.id.dDue).text = st.due

        // Intervalle und „zuletzt“
        val rows = findViewById<LinearLayout>(R.id.dRows)
        rows.removeAllViews()
        addRow(rows, "Intervall Kilometer", Wartung.intervalKmText(item.kmInterval), true, false) { editKm(item) }
        addRow(rows, "Intervall Zeit", Wartung.intervalMonthText(item.monthInterval), true, false) { editMonths(item) }
        addRow(rows, "Zuletzt erledigt", Wartung.lastText(item), false, true) { editLast(item) }

        findViewById<TextView>(R.id.dDoneText).text = "Erledigt bei ${odoText()}"
        findViewById<View>(R.id.dReset).visibility = if (item.custom) View.VISIBLE else View.GONE

        // Material
        val parts = findViewById<LinearLayout>(R.id.dParts)
        parts.removeAllViews()
        val vehicle = Wartung.vehicle(this)
        if (item.def.parts.isEmpty()) {
            val e = LayoutInflater.from(this).inflate(R.layout.item_empty, parts, false)
            (e as TextView).text = "Keine Angaben hinterlegt."
            parts.addView(e)
        } else {
            item.def.parts.forEachIndexed { i, (label, value) ->
                val row = LayoutInflater.from(this).inflate(R.layout.item_part, parts, false)
                row.findViewById<TextView>(R.id.partLabel).text = label
                row.findViewById<TextView>(R.id.partValue).text = value
                if (i == item.def.parts.size - 1) row.findViewById<View>(R.id.partDivider).visibility = View.GONE
                parts.addView(row)
            }
        }
        findViewById<TextView>(R.id.dPartsNote).text = if (vehicle != null) Wartung.partsNote(vehicle) else ""

        // Verlauf
        val hist = findViewById<LinearLayout>(R.id.dHistory)
        hist.removeAllViews()
        if (item.history.isEmpty()) {
            val v = LayoutInflater.from(this).inflate(R.layout.item_empty, hist, false)
            (v as TextView).text = "Noch nichts eingetragen."
            hist.addView(v)
        } else {
            item.history.forEachIndexed { i, (d, km) ->
                val km0 = if (km >= 0) "${Fmt.int.format(km.roundToInt())} km" else "–"
                addRow(hist, d.format(dateFmt), km0, false, i == item.history.size - 1, null)
            }
        }

        val v = Wartung.vehicle(this)
        val base = if (v != null) Wartung.templateNote(v) else ""
        val taxi = if (Wartung.taxi(this) && item.def.taxiKm != item.def.km && !item.custom)
            " Im Taxi-Betrieb gilt das kürzere Intervall." else ""
        findViewById<TextView>(R.id.dNote).text = "$base$taxi Maßgeblich ist dein Serviceheft."
    }

    private fun addRow(parent: LinearLayout, label: String, value: String, link: Boolean, last: Boolean, onClick: (() -> Unit)?) {
        val row = LayoutInflater.from(this).inflate(R.layout.item_row, parent, false)
        row.findViewById<TextView>(R.id.rowLabel).text = label
        row.findViewById<TextView>(R.id.rowValue).apply {
            text = value
            if (link) {
                setTextColor(color(R.color.link))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        }
        row.findViewById<View>(R.id.rowChevron).visibility = if (onClick != null && !link) View.VISIBLE else View.GONE
        if (last) row.findViewById<View>(R.id.rowDivider).visibility = View.GONE
        val body = row.findViewById<View>(R.id.rowBody)
        if (onClick != null) body.setOnClickListener { onClick() } else { body.isClickable = false; body.background = null }
        parent.addView(row)
    }

    private fun numberDialog(title: String, msg: String, current: Int, hint: String, onSave: (Int) -> Unit) {
        val input = EditText(this).apply {
            keyListener = DigitsKeyListener.getInstance("0123456789")
            setRawInputType(InputType.TYPE_CLASS_NUMBER)
            this.hint = hint
            textSize = 22f
            if (current > 0) setText(current.toString())
            setSelectAllOnFocus(true)
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setView(box)
            .setNegativeButton("Abbrechen", null)
            .setPositiveButton("Speichern") { _, _ ->
                onSave(input.text.toString().toIntOrNull() ?: 0)
                render()
            }
            .show()
        input.requestFocus()
    }

    private fun editKm(item: Wartung.Item) = numberDialog(
        "Intervall Kilometer", "Alle wie viele Kilometer? 0 = nur nach Zeit.", item.kmInterval, "z. B. 7500"
    ) { Wartung.setIntervals(this, id, it, item.monthInterval) }

    private fun editMonths(item: Wartung.Item) = numberDialog(
        "Intervall Zeit", "Alle wie viele Monate? 0 = nur nach Kilometern.", item.monthInterval, "z. B. 6"
    ) { Wartung.setIntervals(this, id, item.kmInterval, it) }

    /** Zuletzt erledigt nachtragen: zuerst Km-Stand, dann Datum. */
    private fun editLast(item: Wartung.Item) {
        val input = EditText(this).apply {
            keyListener = DigitsKeyListener.getInstance("0123456789")
            setRawInputType(InputType.TYPE_CLASS_NUMBER)
            hint = "Km-Stand, z. B. 198100"
            textSize = 22f
            val pre = if (item.lastKm >= 0) item.lastKm else odoKm()
            setText(pre.roundToInt().toString())
            setSelectAllOnFocus(true)
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        AlertDialog.Builder(this)
            .setTitle("Zuletzt erledigt")
            .setMessage("Bei welchem Km-Stand? Leer lassen, wenn du es nicht weißt. Danach wählst du das Datum.")
            .setView(box)
            .setNegativeButton("Abbrechen", null)
            .setPositiveButton("Weiter") { _, _ ->
                val km = input.text.toString().toDoubleOrNull() ?: -1.0
                val d = item.lastDate ?: LocalDate.now()
                DatePickerDialog(this, { _, y, m, day ->
                    Wartung.markDone(this, id, km, LocalDate.of(y, m + 1, day))
                    render()
                }, d.year, d.monthValue - 1, d.dayOfMonth).apply {
                    datePicker.maxDate = System.currentTimeMillis()
                    show()
                }
            }
            .show()
        input.requestFocus()
    }
}
