package app.zadaniya
import android.Manifest
import android.app.*
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.*

class Main : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
        if (!Settings.canDrawOverlays(this))
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        show()
    }
    private fun show() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 60, 40, 60) }
        fun button(s: String, f: () -> Unit) = box.addView(Button(this).apply { text = s; setOnClickListener { f() } })
        button("+ Добавить задание") { add() }
        Store.load(this).forEach { t ->
            button("%02d:%02d  %s%s".format(t.h, t.m, t.name, if (t.skip) " (можно скипнуть)" else "")) {
                AlertDialog.Builder(this).setTitle(t.name)
                    .setPositiveButton("Проверить сейчас") { _, _ -> startActivity(Intent(this, Lock::class.java).putExtra("id", t.id)) }
                    .setNegativeButton("Удалить") { _, _ -> Store.cancel(this, t.id); Store.save(this, Store.load(this) - t); show() }
                    .show()
            }
        }
        val dpm = getSystemService(DevicePolicyManager::class.java)
        if (dpm.isDeviceOwnerApp(packageName))
            button("Отключить жёсткую блокировку") { @Suppress("DEPRECATION") dpm.clearDeviceOwnerApp(packageName); show() }
        setContentView(ScrollView(this).apply { addView(box) })
    }
    private fun add() {
        val name = EditText(this).apply { hint = "Например: почистить зубы" }
        val time = TimePicker(this).apply { setIs24HourView(true) }
        val proof = Spinner(this).apply { adapter = ArrayAdapter(this@Main, android.R.layout.simple_spinner_dropdown_item, PROOFS) }
        val skip = CheckBox(this).apply { text = "Можно скипнуть" }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; listOf(name, proof, skip, time).forEach { addView(it) } }
        AlertDialog.Builder(this).setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Сохранить") { _, _ ->
                val t = Task((System.currentTimeMillis() / 1000).toInt(), name.text.toString().ifBlank { "Задание" },
                    time.hour, time.minute, skip.isChecked, proof.selectedItemPosition)
                Store.save(this, Store.load(this) + t); Store.schedule(this, t); show()
            }.show()
    }
}
