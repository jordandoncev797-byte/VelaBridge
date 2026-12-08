package com.vela.bridge

import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var commandInput: EditText
    private lateinit var logOutput: TextView

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        val granted = grantResult == PackageManager.PERMISSION_GRANTED
        updateStatus()
        appendLog(if (granted) "[OK] Shizuku достъпът е разрешен." else "[ERR] Достъпът е отказан.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0B0D"))
            setPadding(48, 80, 48, 48)
        }

        val title = TextView(this).apply {
            text = "VelaBridge"
            textSize = 26f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }

        statusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 16, 0, 32)
        }

        val btnPerm = makeButton("1. Свържи със Shizuku", "#1F2937") {
            requestShizukuPermission()
        }

        val cmdLabel = TextView(this).apply {
            text = "Команда за стартиране (можеш да я редактираш):"
            textSize = 13f
            setTextColor(Color.parseColor("#9CA3AF"))
            setPadding(0, 32, 0, 12)
        }

        commandInput = EditText(this).apply {
            setText("am start -n com.xiaomi.wearable/com.xiaomi.fitness.thirdapp.ThirdAppDebugActivity")
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#18181B"))
            setPadding(24, 24, 24, 24)
            textSize = 13f
            typeface = Typeface.MONOSPACE
        }

        val btnLaunch = makeButton("2. Отвори Debug менюто", "#2563EB") {
            runShizukuCommand(commandInput.text.toString().trim())
        }

        val btnScan = makeButton("Сканирай Mi Fitness за скрити менюта", "#374151") {
            val scanCmd = "dumpsys package com.xiaomi.wearable | grep -iE 'debug|third|quick|vela|app' | grep -i 'com.xiaomi'"
            runShizukuCommand(scanCmd)
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply { topMargin = 32 }
            setBackgroundColor(Color.parseColor("#111114"))
            setPadding(24, 24, 24, 24)
        }

        logOutput = TextView(this).apply {
            text = "Готовност. Стартирай Shizuku и натисни бутон 1.\n"
            textSize = 12f
            setTextColor(Color.parseColor("#D1D5DB"))
            typeface = Typeface.MONOSPACE
        }
        scroll.addView(logOutput)

        root.addView(title)
        root.addView(statusText)
        root.addView(btnPerm)
        root.addView(cmdLabel)
        root.addView(commandInput)
        root.addView(btnLaunch)
        root.addView(btnScan)
        root.addView(scroll)

        setContentView(root)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        updateStatus()
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeRequestPermissionResultListener(permissionListener)
    }

    private fun makeButton(label: String, hexColor: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor(hexColor))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 20 }
            setOnClickListener { onClick() }
        }
    }

    private fun updateStatus() {
        val running = Shizuku.pingBinder()
        val granted = running && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        statusText.text = when {
            !running -> "Статус: Shizuku не работи (стартирай го първо)"
            !granted -> "Статус: Shizuku работи, но няма разрешение"
            else -> "Статус: Активен и готов"
        }
        statusText.setTextColor(
            when {
                granted -> Color.parseColor("#34D399")
                running -> Color.parseColor("#FBBF24")
                else -> Color.parseColor("#F87171")
            }
        )
    }

    private fun requestShizukuPermission() {
        if (!Shizuku.pingBinder()) {
            appendLog("[ERR] Shizuku услугата не е стартирана.")
            updateStatus()
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            appendLog("[OK] Вече имаш разрешение.")
            updateStatus()
        } else {
            Shizuku.requestPermission(1001)
        }
    }

    private fun runShizukuCommand(cmd: String) {
        if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            appendLog("[ERR] Няма активна връзка със Shizuku.")
            updateStatus()
            return
        }

        appendLog("\n> $cmd")
        thread {
            try {
                val method = Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java
                )
                method.isAccessible = true
                val process = method.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process

                val out = BufferedReader(InputStreamReader(process.inputStream)).readText()
                val err = BufferedReader(InputStreamReader(process.errorStream)).readText()
                val exitCode = process.waitFor()

                runOnUiThread {
                    if (out.isNotBlank()) appendLog(out.trim())
                    if (err.isNotBlank()) appendLog("[STDERR] ${err.trim()}")
                    appendLog("[Exit code: $exitCode]")
                }
            } catch (e: Exception) {
                runOnUiThread {
                    appendLog("[EXCEPTION] ${e.message}")
                }
            }
        }
    }

    private fun appendLog(msg: String) {
        logOutput.append("$msg\n")
    }
}
