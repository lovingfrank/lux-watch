// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.view.Gravity
import android.view.Window
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import com.luxwatch.gadget.config.ProxyProfile
import com.luxwatch.gadget.pairing.TokenTransfer
import java.io.File

class ConfigurationActivity : Activity() {
    private var receiver: TokenReceiver? = null
    private val handler = Handler(Looper.getMainLooper())
    private var receiveAfterPermission: (() -> Unit)? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LanguageSettings.wrap(base))
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        val receiving = receiver
        receiver = null
        receiving?.stop()
        receiveAfterPermission = null
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == 100 && results.isNotEmpty() && results.all { it == PackageManager.PERMISSION_GRANTED }) {
            receiveAfterPermission?.invoke()
        } else if (requestCode == 100) {
            Toast.makeText(this, R.string.bluetooth_permission_needed, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val prefs = getSharedPreferences("lux_configuration", MODE_PRIVATE)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding * 2)
        }
        fun label(resource: Int) { column.addView(TextView(this).apply { setText(resource) }) }
        fun button(resource: Int, action: (Button) -> Unit): Button = Button(this).apply {
            setText(resource)
            isAllCaps = false
            setOnClickListener { action(this) }
            column.addView(this)
        }
        label(R.string.language)
        val language = Spinner(this).apply {
            adapter = ArrayAdapter(this@ConfigurationActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf(getString(R.string.language_system), "English", "简体中文"))
            setSelection(listOf("", "en", "zh-CN").indexOf(prefs.getString("language", "")).coerceAtLeast(0))
        }
        column.addView(language)
        label(R.string.proxy)
        val file = File(noBackupFilesDir, "socks.json")
        val previous = runCatching { ProxyProfile.parse(file.readText()) }.getOrNull()
        val types = listOf("direct") + ProxyProfile.TYPES
        val type = Spinner(this).apply {
            adapter = ArrayAdapter(this@ConfigurationActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf(getString(R.string.proxy_direct), "HTTP", getString(R.string.proxy_https_tls), "SOCKS5"))
            setSelection(types.indexOf(previous?.type ?: "direct"))
        }
        column.addView(type)
        fun field(resource: Int, value: String, secret: Boolean = false): EditText {
            label(resource)
            return EditText(this).apply {
                setText(value)
                setSingleLine()
                inputType = if (secret) 129 else 1
                column.addView(this)
            }
        }
        val host = field(R.string.proxy_host, previous?.host.orEmpty())
        val port = field(R.string.proxy_port, previous?.port?.toString().orEmpty()).apply { inputType = 2 }
        val user = field(R.string.proxy_username, previous?.username.orEmpty())
        val password = field(R.string.proxy_password, previous?.password.orEmpty(), true)
        val status = TextView(this)
        column.addView(status)
        button(R.string.phone_setup_page) { showSetupQr() }
        val receiveButton = button(R.string.receive_from_phone) { }
        val startReceiving: () -> Unit = {
            receiver?.stop()
            lateinit var transfer: TokenReceiver
            transfer = TokenReceiver(this,
                onReceived = { payload ->
                    if (receiver === transfer) {
                        val incoming = ProxyProfile.parse(payload)
                        type.setSelection(types.indexOf(incoming.type))
                        host.setText(incoming.host)
                        port.setText(incoming.port.toString())
                        user.setText(incoming.username)
                        password.setText(incoming.password)
                        status.setText(R.string.profile_review_save)
                    }
                },
                onInvalid = { if (receiver === transfer) status.setText(R.string.proxy_profile_invalid) },
                onError = {
                    if (receiver === transfer) {
                        receiver = null
                        transfer.stop()
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        status.setText(R.string.bluetooth_unavailable)
                    }
                },
                validate = { runCatching { ProxyProfile.parse(it) }.isSuccess },
                onDisconnected = {
                    if (receiver === transfer && transfer.status != TokenTransfer.Status.SAVED) {
                        receiver = null
                        transfer.stop()
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        status.setText(R.string.phone_disconnected)
                    }
                },
            )
            try {
                transfer.start()
                receiver = transfer
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                status.setText(R.string.phone_waiting)
                handler.postDelayed({
                    if (receiver === transfer && transfer.status != TokenTransfer.Status.SAVED) {
                        transfer.stop()
                        receiver = null
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        status.setText(R.string.phone_receive_timeout)
                    }
                }, 120_000)
            } catch (_: Exception) {
                transfer.stop()
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                status.setText(R.string.bluetooth_unavailable)
            }
        }
        receiveAfterPermission = startReceiving
        receiveButton.setOnClickListener {
            val missing = BlePairingServer.requiredPermissions().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isEmpty()) startReceiving() else requestPermissions(missing.toTypedArray(), 100)
        }
        button(R.string.save_configuration) { save ->
            val selected = types[type.selectedItemPosition]
            val profile = if (selected == "direct") null else runCatching {
                ProxyProfile(selected, host.text.toString().trim().removeSurrounding("[", "]"),
                    port.text.toString().toIntOrNull() ?: 0, user.text.toString(), password.text.toString())
            }.getOrElse {
                status.setText(R.string.proxy_settings_invalid)
                return@button
            }
            try {
                if (profile == null) {
                    check(!file.exists() || file.delete())
                } else {
                    val temp = File(noBackupFilesDir, "proxy.tmp")
                    temp.writeText(profile.toJson())
                    check(temp.renameTo(file))
                }
                check(prefs.edit().putString("language", listOf("", "en", "zh-CN")[language.selectedItemPosition])
                    .putLong("revision", prefs.getLong("revision", 0) + 1).commit())
                receiver?.status = TokenTransfer.Status.SAVED
                status.setText(R.string.configuration_saved)
                save.isEnabled = false
                receiveButton.isEnabled = false
                // Keep GATT alive long enough for the phone to read the saved acknowledgement.
                handler.postDelayed({
                    LuxRuntime.reloadConfiguration(this)
                    LuxRuntime.onFaceNudge?.invoke()
                    finish()
                }, if (receiver != null) 1800L else 0L)
            } catch (_: Exception) {
                status.setText(R.string.configuration_save_failed)
            }
        }
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun showSetupQr() {
        val metrics = resources.displayMetrics
        val diameter = minOf(metrics.widthPixels, metrics.heightPixels)
        val side = (diameter * 0.46f).toInt().coerceAtLeast(1)
        val bits = com.google.zxing.MultiFormatWriter().encode(PHONE_SETUP_URL,
            com.google.zxing.BarcodeFormat.QR_CODE, side, side)
        val pixels = IntArray(side * side) { i -> if (bits[i % side, i / side]) Color.BLACK else Color.WHITE }
        val bitmap = android.graphics.Bitmap.createBitmap(pixels, side, side, android.graphics.Bitmap.Config.ARGB_8888)
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        content.addView(ImageView(this).apply {
            setImageBitmap(bitmap)
            contentDescription = getString(R.string.phone_setup_page)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, FrameLayout.LayoutParams(side, side, Gravity.CENTER))
        content.addView(TextView(this).apply {
            setText(R.string.phone_setup_page)
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
        }, FrameLayout.LayoutParams((diameter * 0.70f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = (diameter * 0.14f).toInt() })
        content.addView(Button(this).apply {
            setText(android.R.string.ok)
            isAllCaps = false
            setOnClickListener { dialog.dismiss() }
        }, FrameLayout.LayoutParams((diameter * 0.42f).toInt(), (diameter * 0.15f).toInt(),
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = (diameter * 0.10f).toInt() })
        dialog.setContentView(content)
        dialog.window?.setBackgroundDrawableResource(android.R.color.black)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    companion object {
        const val PHONE_SETUP_URL = "https://lovingfrank.github.io/lux-watch/proxy/"
    }
}
