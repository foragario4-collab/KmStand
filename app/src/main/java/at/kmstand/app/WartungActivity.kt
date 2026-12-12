package at.kmstand.app

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import kotlin.math.floor

/** Übersicht „Wartung“: Fahrzeug, Taxi-Betrieb, alle Punkte nach Dringlichkeit. */
class WartungActivity : AppCompatActivity() {

    private lateinit var swTaxi: SwitchCompat

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_wartung)

        findViewById<View>(R.id.navBack).setOnClickListener { finish() }
        findViewById<View>(R.id.navVehicle).setOnClickListener { openVehicle() }
        findViewById<View>(R.id.emptyBtn).setOnClickListener { openVehicle() }

        swTaxi = findViewById(R.id.swTaxi)
        swTaxi.setOnCheckedChangeListener { _, checked ->
            if (checked != Wartung.taxi(this)) {
                Wartung.setTaxi(this, checked)
                render()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun openVehicle() = startActivity(Intent(this, FahrzeugActivity::class.java))

    private fun color(res: Int) = ContextCompat.getColor(this, res)

    fun levelColor(level: Int) = when (level) {
        Wartung.OVER -> color(R.color.danger)
        Wartung.SOON -> color(R.color.warn)
        Wartung.OK -> color(R.color.go)
        else -> color(R.color.faint)
    }

    private fun render() {
        val v = Wartung.vehicle(this)
        findViewById<View>(R.id.emptyCard).visibility = if (v == null) View.VISIBLE else View.GONE
        findViewById<View>(R.id.planBox).visibility = if (v == null) View.GONE else View.VISIBLE
        findViewById<View>(R.id.navVehicle).visibility = if (v == null) View.GONE else View.VISIBLE
        if (v == null) return

        findViewById<TextView>(R.id.carTitle).text = v.title
        findViewById<TextView>(R.id.carSub).text = v.subtitle

        val odoM = Store.odoM(this)
        val tenths = floor(odoM / 100.0).toLong()
        findViewById<TextView>(R.id.carOdo).text = "${Fmt.int.format(tenths / 10)} km"

        swTaxi.isChecked = Wartung.taxi(this)

        val odo = odoM / 1000.0
        val rows = Wartung.items(this).mapIndexed { i, it -> Triple(i, it, Wartung.status(it, odo)) }
        val rank = { l: Int -> when (l) { Wartung.OVER -> 0; Wartung.SOON -> 1; Wartung.OK -> 2; else -> 3 } }
        val sorted = rows.sortedWith(compareBy<Triple<Int, Wartung.Item, Wartung.Status>>({ rank(it.third.level) }, { it.first }))

        val over = rows.count { it.third.level == Wartung.OVER }
        val soon = rows.count { it.third.level == Wartung.SOON }
        val open = rows.count { it.third.level == Wartung.UNKNOWN }
        chip(findViewById(R.id.chipOver), over, "überfällig", R.color.danger)
        chip(findViewById(R.id.chipSoon), soon, "bald fällig", R.color.warn)
        findViewById<View>(R.id.chipRow).visibility = if (over + soon > 0) View.VISIBLE else View.GONE

        val list = findViewById<LinearLayout>(R.id.itemList)
        list.removeAllViews()
        val inf = LayoutInflater.from(this)
        sorted.forEachIndexed { idx, (_, item, st) ->
            val row = inf.inflate(R.layout.item_wartung, list, false)
            val c = levelColor(st.level)
            row.findViewById<View>(R.id.wDot).backgroundTintList = ColorStateList.valueOf(c)
            row.findViewById<TextView>(R.id.wName).text = item.def.name
            row.findViewById<TextView>(R.id.wRemain).apply {
                text = st.remain
                setTextColor(if (st.level == Wartung.UNKNOWN) color(R.color.link) else c)
            }
            row.findViewById<BarView>(R.id.wBar).set(st.fraction, c)
            row.findViewById<TextView>(R.id.wSub).text = st.sub
            if (idx == sorted.size - 1) row.findViewById<View>(R.id.wDivider).visibility = View.GONE
            row.findViewById<View>(R.id.wBody).setOnClickListener {
                startActivity(Intent(this, WartungDetailActivity::class.java).putExtra("id", item.def.id))
            }
            list.addView(row)
        }

        val hint = if (open > 0) "Tippe auf einen Punkt und trag ein, wann er zuletzt gemacht wurde. " else ""
        findViewById<TextView>(R.id.wNote).text =
            hint + Wartung.templateNote(v) + " Maßgeblich ist das Serviceheft deines Autos – jeder Wert lässt sich ändern."
    }

    private fun chip(tv: TextView, n: Int, label: String, colorRes: Int) {
        tv.visibility = if (n > 0) View.VISIBLE else View.GONE
        tv.text = "●  $n $label"
        tv.setTextColor(color(colorRes))
    }
}
