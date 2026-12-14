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
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import rikka.shizuku.Shizuku

class MainActivity : Activity() {

    private lateinit var freezer: Freezer
    private val worker = Executors.newSingleThreadExecutor()

    private var allApps: List<AppEntry> = emptyList()
    private var shownApps: List<AppEntry> = emptyList()

    private lateinit var search: EditText
    private lateinit var showSystem: CheckBox
    private lateinit var status: TextView
    private lateinit var adapter: AppAdapter

    // Cuando Shizuku arranca, se para o responde a la petición de permiso, refrescamos la pantalla.
    private val onShizukuReady = Shizuku.OnBinderReceivedListener { runOnUiThread { refreshScreen() } }
    private val onShizukuDead = Shizuku.OnBinderDeadListener { runOnUiThread { refreshScreen() } }
    private val onPermissionResult =
        Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread { refreshScreen() } }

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

        findViewById<Button>(R.id.setupButton).setOnClickListener {
            if (ShizukuShell.isRunning()) ShizukuShell.requestPermission() else refreshScreen()
        }

        Shizuku.addBinderReceivedListenerSticky(onShizukuReady)
        Shizuku.addBinderDeadListener(onShizukuDead)
        Shizuku.addRequestPermissionResultListener(onPermissionResult)
    }

    override fun onResume() {
        super.onResume()
        refreshScreen()
    }

    private fun refreshScreen() {
        invalidateOptionsMenu()
        val setupView = findViewById<View>(R.id.setupView)
        val mainView = findViewById<View>(R.id.mainView)
        val mode = freezer.mode()
        if (mode != Freezer.Mode.NONE) {
            setupView.visibility = View.GONE
            mainView.visibility = View.VISIBLE
            title = if (mode == Freezer.Mode.DEVICE_OWNER) "Frezzer · Device Owner" else "Frezzer · Shizuku"
            reload()
            return
        }
        mainView.visibility = View.GONE
        setupView.visibility = View.VISIBLE
        title = "Frezzer"
        val button = findViewById<Button>(R.id.setupButton)
        val text = findViewById<TextView>(R.id.setupText)
        if (ShizukuShell.isRunning()) {
            text.text = PERMISSION_TEXT
            button.text = "Dar permiso a Frezzer"
        } else {
            text.text = SETUP_TEXT
            button.text = "Ya lo activé, comprobar"
        }
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(onShizukuReady)
        Shizuku.removeBinderDeadListener(onShizukuDead)
        Shizuku.removeRequestPermissionResultListener(onPermissionResult)
        worker.shutdownNow()
        super.onDestroy()
    }

    // ---- Menú ----

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (freezer.mode() == Freezer.Mode.NONE) return false
        menu.add(0, MENU_UNFREEZE_ALL, 0, "Descongelar todas")
        if (freezer.isDeviceOwner()) menu.add(0, MENU_REMOVE_OWNER, 1, "Quitar Device Owner")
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
                            refreshScreen()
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
            toast("${app.label} está protegida: congelarla podría dejar el móvil inservible o sin forma de deshacerlo")
            return
        }
        val target = !app.frozen
        worker.execute {
            val error = freezer.setFrozen(app.packageName, target)
            runOnUiThread {
                if (error == null) {
                    app.frozen = target
                    toast(if (target) "❄ ${app.label} congelada" else "${app.label} descongelada")
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("No se pudo cambiar ${app.label}")
                        .setMessage(error)
                        .setPositiveButton("OK", null)
                        .show()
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
            ❄ Activa Shizuku para empezar

            Frezzer usa Shizuku para congelar apps sin root y sin quitar tus cuentas.

            1. Instala Shizuku (desde Google Play o desde GitHub: github.com/RikkaApps/Shizuku/releases).

            2. Activa las opciones de desarrollador: Ajustes > Información del teléfono > toca 7 veces "Número de compilación".

            3. Conéctate a una red Wi-Fi y, en Opciones de desarrollador, activa "Depuración inalámbrica".

            4. Abre Shizuku > "Iniciar mediante depuración inalámbrica" > "Emparejamiento" y sigue los pasos (te pedirá el código de vinculación que sale en Depuración inalámbrica). Luego pulsa "Iniciar".

            5. Vuelve aquí y pulsa el botón de abajo.

            Después de reiniciar el móvil tendrás que volver a pulsar "Iniciar" en Shizuku. Las apps que congelaste siguen congeladas aunque Shizuku esté apagado.
        """.trimIndent()

        private val PERMISSION_TEXT = """
            ❄ Shizuku está activo

            Solo falta que le des permiso a Frezzer. Pulsa el botón y elige "Permitir siempre".
        """.trimIndent()
    }
}
