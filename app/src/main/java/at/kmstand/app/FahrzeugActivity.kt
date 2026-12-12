package at.kmstand.app

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.time.LocalDate

/** Fahrzeug wählen: Marke, Modell, Baujahr, Motor → Wartungsplan laden. */
class FahrzeugActivity : AppCompatActivity() {

    private var brand = "Toyota"
    private var model = "RAV4"
    private var year = 2023
    private var engine = "2.5 Vollhybrid"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fahrzeug)

        Wartung.vehicle(this)?.let { brand = it.brand; model = it.model; year = it.year; engine = it.engine }

        findViewById<View>(R.id.navBack).setOnClickListener { finish() }
        findViewById<View>(R.id.fLoad).setOnClickListener {
            Wartung.setVehicle(this, Wartung.Vehicle(brand, model, year, engine))
            finish()
        }
        render()
    }

    private fun render() {
        val rows = findViewById<LinearLayout>(R.id.fRows)
        rows.removeAllViews()
        addRow(rows, "Marke", brand, false) { pickBrand() }
        addRow(rows, "Modell", model, false) { pickModel() }
        addRow(rows, "Baujahr", year.toString(), false) { pickYear() }
        addRow(rows, "Motor", engine, true) { pickEngine() }

        val defs = Wartung.template(Wartung.Vehicle(brand, model, year, engine))
        findViewById<TextView>(R.id.fPlan).text = defs.joinToString(", ") { it.name } + "."
    }

    private fun addRow(parent: LinearLayout, label: String, value: String, last: Boolean, onClick: () -> Unit) {
        val row = LayoutInflater.from(this).inflate(R.layout.item_row, parent, false)
        row.findViewById<TextView>(R.id.rowLabel).text = label
        row.findViewById<TextView>(R.id.rowValue).text = value
        if (last) row.findViewById<View>(R.id.rowDivider).visibility = View.GONE
        row.findViewById<View>(R.id.rowBody).setOnClickListener { onClick() }
        parent.addView(row)
    }

    private fun choose(title: String, options: List<String>, current: String, other: String?, onPick: (String) -> Unit) {
        val all = if (other != null) options + other else options
        val checked = all.indexOf(current).let { if (it < 0 && other != null && current.isNotEmpty()) all.size - 1 else it }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(all.toTypedArray(), checked) { d, which ->
                d.dismiss()
                if (other != null && which == all.size - 1) textDialog(title, if (current in options) "" else current, onPick)
                else onPick(all[which])
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun textDialog(title: String, current: String, onSave: (String) -> Unit) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setText(current)
            textSize = 20f
            setSelectAllOnFocus(true)
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(box)
            .setNegativeButton("Abbrechen", null)
            .setPositiveButton("Übernehmen") { _, _ ->
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) onSave(t)
            }
            .show()
        input.requestFocus()
    }

    private fun pickBrand() = choose("Marke", Wartung.BRANDS, brand, "Andere …") {
        if (it != brand) {
            brand = it
            model = Wartung.models(it).firstOrNull() ?: ""
            engine = Wartung.engines(it).first()
        }
        render()
        if (model.isEmpty()) pickModel()
    }

    private fun pickModel() {
        val list = Wartung.models(brand)
        if (list.isEmpty()) textDialog("Modell", model) { model = it; render() }
        else choose("Modell", list, model, "Anderes …") { model = it; render() }
    }

    private fun pickYear() {
        val now = LocalDate.now().year
        val years = (now downTo 2005).map { it.toString() }
        choose("Baujahr", years, year.toString(), null) { year = it.toInt(); render() }
    }

    private fun pickEngine() = choose("Motor", Wartung.engines(brand), engine, "Anderer …") { engine = it; render() }
}
