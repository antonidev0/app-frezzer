package dev.antoni.frezzer

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var freezer: Freezer
    private val worker = Executors.newSingleThreadExecutor()

    private var allApps: List<AppEntry> = emptyList()
    private var shownApps: List<AppEntry> = emptyList()

    private lateinit var search: EditText
    private lateinit var showSystem: CheckBox
    private lateinit var status: TextView
    private lateinit var adapter: AppAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        freezer = Freezer(this)

        search = findViewById(R.id.search)
        showSystem = findViewById(R.id.showSystem)
        status = findViewById(R.id.status)
        adapter = AppAdapter()

        val list = findViewById<ListView>(R.id.list)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ -> toggle(shownApps[position]) }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = applyFilter()
        })
        showSystem.setOnCheckedChangeListener { _, _ -> reload() }
    }

    override fun onResume() {
        super.onResume()
        invalidateOptionsMenu()
        if (freezer.isDeviceOwner()) {
            findViewById<View>(R.id.setupView).visibility = View.GONE
            findViewById<View>(R.id.mainView).visibility = View.VISIBLE
            reload()
        } else {
            findViewById<View>(R.id.mainView).visibility = View.GONE
            findViewById<View>(R.id.setupView).visibility = View.VISIBLE
            findViewById<TextView>(R.id.setupText).text = SETUP_TEXT
        }
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    // ---- Menú ----

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (!freezer.isDeviceOwner()) return false
        menu.add(0, MENU_UNFREEZE_ALL, 0, "Descongelar todas")
        menu.add(0, MENU_REMOVE_OWNER, 1, "Quitar Device Owner")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            MENU_UNFREEZE_ALL -> {
                worker.execute {
                    val n = freezer.unfreezeAll()
                    runOnUiThread {
                        toast("$n apps descongeladas")
                        reload()
                    }
                }
            }
            MENU_REMOVE_OWNER -> confirmRemoveOwner()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun confirmRemoveOwner() {
        AlertDialog.Builder(this)
            .setTitle("Quitar Device Owner")
            .setMessage(
                "Se descongelarán todas las apps y Frezzer dejará de ser administradora " +
                    "del móvil. Después podrás desinstalarla con normalidad.\n\n" +
                    "Para volver a usarla tendrás que repetir el comando de adb."
            )
            .setPositiveButton("Quitar") { _, _ ->
                worker.execute {
                    val error = try {
                        freezer.removeDeviceOwner(); null
                    } catch (e: Exception) {
                        e.message ?: e.toString()
                    }
                    runOnUiThread {
                        if (error == null) {
                            toast("Frezzer ya no es Device Owner")
                            recreate()
                        } else {
                            toast("No se pudo: $error")
                        }
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---- Lista de apps ----

    private fun reload() {
        status.text = "Cargando apps…"
        val includeSystem = showSystem.isChecked
        worker.execute {
            val apps = freezer.loadApps(includeSystem)
            runOnUiThread {
                allApps = apps
                applyFilter()
            }
        }
    }

    private fun applyFilter() {
        val q = search.text.toString().trim().lowercase()
        shownApps = if (q.isEmpty()) allApps else allApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
        val frozenCount = allApps.count { it.frozen }
        status.text = "${shownApps.size} apps · $frozenCount congeladas"
        adapter.notifyDataSetChanged()
    }

    private fun toggle(app: AppEntry) {
        if (app.isProtected) {
            toast("${app.label} está protegida: congelarla podría dejar el móvil inservible")
            return
        }
        val target = !app.frozen
        worker.execute {
            val ok = freezer.setFrozen(app.packageName, target)
            runOnUiThread {
                if (ok) {
                    app.frozen = target
                    toast(if (target) "❄ ${app.label} congelada" else "${app.label} descongelada")
                } else {
                    toast("Android no permitió cambiar ${app.label}")
                }
                applyFilter()
            }
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private inner class AppAdapter : BaseAdapter() {
        override fun getCount() = shownApps.size
        override fun getItem(position: Int) = shownApps[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.item_app, parent, false)
            val app = shownApps[position]
            view.findViewById<ImageView>(R.id.icon).setImageDrawable(app.icon)
            view.findViewById<TextView>(R.id.label).text =
                if (app.frozen) "❄ ${app.label}" else app.label
            view.findViewById<TextView>(R.id.detail).text = buildString {
                append(app.packageName)
                if (app.isProtected) append(" · protegida")
                else if (app.isSystem) append(" · sistema")
            }
            val sw = view.findViewById<Switch>(R.id.toggle)
            sw.setOnCheckedChangeListener(null)
            sw.isChecked = app.frozen
            sw.isEnabled = !app.isProtected
            sw.setOnCheckedChangeListener { button, checked ->
                if (checked != app.frozen) {
                    button.isChecked = app.frozen // se actualizará cuando Android confirme
                    toggle(app)
                }
            }
            view.alpha = if (app.isProtected) 0.5f else 1f
            return view
        }
    }

    companion object {
        private const val MENU_UNFREEZE_ALL = 1
        private const val MENU_REMOVE_OWNER = 2

        private val SETUP_TEXT = """
            ❄ Frezzer todavía no es Device Owner

            Sin ese permiso Android no deja congelar otras apps. Para activarlo:

            1. Ve a Ajustes > Cuentas y elimina todas las cuentas (Google, Samsung, etc.). Podrás volver a añadirlas después.

            2. Activa la depuración USB y conecta el móvil al ordenador.

            3. En el ordenador ejecuta:

            adb shell dpm set-device-owner dev.antoni.frezzer/.AdminReceiver

            4. Vuelve a abrir esta app.

            Tienes todos los detalles en el README del repositorio.
        """.trimIndent()
    }
}
