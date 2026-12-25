package com.abozein.wifimanager

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/** إضافة/تعديل جهاز وحصصه (مدة، جيجات، سرعة، مواعيد سماح). */
class DeviceEditActivity : AppCompatActivity() {

    private var editingId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_device_edit)

        val name = findViewById<EditText>(R.id.nameInput)
        val mac = findViewById<EditText>(R.id.macInput)
        val hours = findViewById<EditText>(R.id.hoursInput)
        val gb = findViewById<EditText>(R.id.gbInput)
        val speed = findViewById<EditText>(R.id.speedInput)
        val allowFrom = findViewById<EditText>(R.id.allowFromInput)
        val allowTo = findViewById<EditText>(R.id.allowToInput)
        val usedGb = findViewById<EditText>(R.id.usedGbInput)
        val deleteBtn = findViewById<Button>(R.id.deleteBtn)

        editingId = intent.getLongExtra("deviceId", -1L)
        val router = intent.getStringExtra("router") ?: "huawei"
        val devices = DeviceStore.load(this)
        val existing = devices.firstOrNull { it.id == editingId }

        if (existing != null) {
            findViewById<TextView>(R.id.editTitle).text = "تعديل جهاز"
            name.setText(existing.name)
            mac.setText(existing.mac)
            if (existing.hoursPerDay > 0) hours.setText(existing.hoursPerDay.toString())
            if (existing.gbPerMonth > 0) gb.setText(existing.gbPerMonth.toString())
            if (existing.speedMbps > 0) speed.setText(existing.speedMbps.toString())
            allowFrom.setText(existing.allowFrom)
            allowTo.setText(existing.allowTo)
            usedGb.setText(existing.usedGb.toString())
            deleteBtn.visibility = View.VISIBLE
        }

        deleteBtn.setOnClickListener {
            DeviceStore.save(this, devices.filter { it.id != editingId })
            Toast.makeText(this, "تم حذف الجهاز من التطبيق", Toast.LENGTH_SHORT).show()
            finish()
        }

        findViewById<Button>(R.id.saveBtn).setOnClickListener {
            val deviceName = name.text.toString().trim()
            val deviceMac = mac.text.toString().trim().uppercase()
            if (deviceName.isBlank() || deviceMac.isBlank()) {
                Toast.makeText(this, "اكتب اسم الجهاز وعنوان MAC", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val device = existing ?: Device(router = router)
            device.name = deviceName
            device.mac = deviceMac
            device.hoursPerDay = hours.text.toString().toDoubleOrNull() ?: 0.0
            device.gbPerMonth = gb.text.toString().toDoubleOrNull() ?: 0.0
            device.speedMbps = speed.text.toString().toDoubleOrNull() ?: 0.0
            device.allowFrom = allowFrom.text.toString().trim()
            device.allowTo = allowTo.text.toString().trim()
            device.usedGb = usedGb.text.toString().toDoubleOrNull() ?: 0.0

            val updated = DeviceStore.load(this).toMutableList()
            val index = updated.indexOfFirst { it.id == device.id }
            if (index >= 0) updated[index] = device else updated.add(device)
            DeviceStore.save(this, updated)
            Toast.makeText(this, "تم الحفظ", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
