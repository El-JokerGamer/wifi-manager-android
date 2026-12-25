package com.abozein.wifimanager

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.RadioButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText

/** شاشة تسجيل الدخول الأولى بمعلومات إدارة الراوتر. */
class LoginActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        val prefs = SecurePrefs.get(this)
        val ipInput = findViewById<TextInputEditText>(R.id.ipInput)
        val userInput = findViewById<TextInputEditText>(R.id.userInput)
        val passInput = findViewById<TextInputEditText>(R.id.passInput)
        val radioHuawei = findViewById<RadioButton>(R.id.radioHuawei)
        val radioTplink = findViewById<RadioButton>(R.id.radioTplink)

        // استرجاع آخر بيانات محفوظة (مشفرة على الجهاز)
        ipInput.setText(prefs.getString("ip", "192.168.1.1"))
        userInput.setText(prefs.getString("username", ""))
        passInput.setText(prefs.getString("password", ""))
        if (prefs.getString("router", "huawei") == "tplink") radioTplink.isChecked = true
        else radioHuawei.isChecked = true

        findViewById<Button>(R.id.connectBtn).setOnClickListener {
            val ip = ipInput.text?.toString()?.trim().orEmpty().ifBlank { "192.168.1.1" }
            val user = userInput.text?.toString()?.trim().orEmpty()
            val pass = passInput.text?.toString().orEmpty()
            if (user.isBlank() || pass.isBlank()) {
                Toast.makeText(this, "اكتب اسم المستخدم وكلمة مرور الراوتر", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val router = if (radioTplink.isChecked) "tplink" else "huawei"
            prefs.edit()
                .putString("ip", ip)
                .putString("username", user)
                .putString("password", pass)
                .putString("router", router)
                .apply()

            startActivity(Intent(this, DashboardActivity::class.java).apply {
                putExtra("router", router)
                putExtra("ip", ip)
                putExtra("username", user)
                putExtra("password", pass)
            })
        }
    }
}
