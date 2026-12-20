// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget

import android.app.Activity
import android.os.Bundle
import android.widget.*
import java.io.File
import org.json.JSONObject

class ConfigurationActivity : Activity() {
    private var receiver: TokenReceiver? = null
    override fun onDestroy() {
        receiver?.stop()
        super.onDestroy()
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val prefs = getSharedPreferences("lux_configuration", MODE_PRIVATE)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 36, 32, 50)
        }
        fun label(text: String) = column.addView(TextView(this).apply { this.text = text })
        label("Language / 语言")
        val language = Spinner(this).apply {
            adapter = ArrayAdapter(this@ConfigurationActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("System / 跟随系统", "English", "简体中文"))
            setSelection(listOf("", "en", "zh-CN").indexOf(prefs.getString("language", "")).coerceAtLeast(0))
        }
        column.addView(language)
        label("Proxy / 代理")
        val file = File(noBackupFilesDir, "socks.json")
        val previous = runCatching { JSONObject(file.readText()) }.getOrNull()
        val type = Spinner(this).apply {
            adapter = ArrayAdapter(this@ConfigurationActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("direct", "http", "https", "socks5"))
            setSelection(listOf("direct", "http", "https", "socks5").indexOf(
                previous?.optString("type", "socks5") ?: "direct").coerceAtLeast(0))
        }
        column.addView(type)
        fun field(name: String, value: String, secret: Boolean = false): EditText {
            label(name)
            return EditText(this).apply {
                setText(value)
                setSingleLine()
                inputType = if (secret) 129 else 1
                column.addView(this)
            }
        }
        val host = field("Host / 服务器", previous?.optString("host") ?: "")
        val port = field("Port / 端口", previous?.optString("port") ?: "")
        port.inputType = 2
        val user = field("Username / 用户名", previous?.optString("username") ?: "")
        val password = field("Password / 密码", previous?.optString("password") ?: "", true)
        column.addView(Button(this).apply {
            text = "Receive from phone / 从手机接收"
            setOnClickListener {
                receiver?.stop()
                val transfer = TokenReceiver(
                    this@ConfigurationActivity,
                    onReceived = { payload ->
                        val incoming = JSONObject(payload)
                        type.setSelection(listOf("direct", "http", "https", "socks5").indexOf(incoming.getString("type")))
                        host.setText(incoming.optString("host"))
                        port.setText(incoming.optString("port"))
                        user.setText(incoming.optString("username"))
                        password.setText(incoming.optString("password"))
                        Toast.makeText(this@ConfigurationActivity, "Review and save / 请核对并保存", Toast.LENGTH_LONG).show()
                    },
                    onInvalid = { Toast.makeText(this@ConfigurationActivity, "Invalid profile", Toast.LENGTH_LONG).show() },
                    onError = { Toast.makeText(this@ConfigurationActivity, "Bluetooth unavailable", Toast.LENGTH_LONG).show() },
                    validate = { payload -> runCatching {
                        val incoming = JSONObject(payload)
                        incoming.getString("type") in listOf("http", "https", "socks5") &&
                            incoming.getString("host").isNotBlank() &&
                            incoming.getInt("port") in 1..65535
                    }.getOrDefault(false) },
                )
                try {
                    transfer.start()
                    receiver = transfer
                    Toast.makeText(this@ConfigurationActivity, "Open phone setup and select watch / 手机页面选择手表", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    transfer.stop()
                    Toast.makeText(this@ConfigurationActivity, "Enable Bluetooth permissions / 请开启蓝牙权限", Toast.LENGTH_LONG).show()
                }
            }
        })
        column.addView(Button(this).apply {
            text = "Save / 保存"
            setOnClickListener {
                try {
                    val selected = type.selectedItem.toString()
                    if (selected == "direct") {
                        if (file.exists() && !file.delete()) error("Cannot save")
                    } else {
                        require(host.text.isNotBlank()) { "Host required" }
                        val number = port.text.toString().toInt()
                        require(number in 1..65535) { "Invalid port" }
                        val profile = JSONObject().put("type", selected)
                            .put("host", host.text.toString().trim()).put("port", number)
                            .put("username", user.text.toString()).put("password", password.text.toString())
                        val temp = File(noBackupFilesDir, "proxy.tmp")
                        temp.writeText(profile.toString())
                        check(temp.renameTo(file)) { "Cannot save" }
                    }
                    receiver?.status = com.luxwatch.gadget.pairing.TokenTransfer.Status.SAVED
                    prefs.edit().putString("language", listOf("", "en", "zh-CN")[language.selectedItemPosition]).commit()
                    Toast.makeText(this@ConfigurationActivity, "Saved. Reopen Lux / 已保存，请重新打开", Toast.LENGTH_LONG).show()
                    finish()
                    android.os.Process.killProcess(android.os.Process.myPid())
                } catch (e: Exception) {
                    Toast.makeText(this@ConfigurationActivity, e.message ?: "Invalid settings", Toast.LENGTH_LONG).show()
                }
            }
        })
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
