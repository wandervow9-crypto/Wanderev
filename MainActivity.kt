package com.example.wandervv

import android.app.Activity
import android.hardware.ConsumerIrManager
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {

    private var samsung = true

    // Название, код Samsung, код LG
    private val buttons = listOf(
        Triple("Питание", 0x02, 0x08),
        Triple("Без звука", 0x0F, 0x09),
        Triple("Громкость +", 0x07, 0x02),
        Triple("Громкость -", 0x0B, 0x03),
        Triple("Канал +", 0x12, 0x00),
        Triple("Канал -", 0x10, 0x01)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }
        screen.addView(TextView(this).apply {
            text = "wanderVV"
            textSize = 32f
        })

        screen.addView(Button(this).apply {
            text = "Телевизор: Samsung"
            setOnClickListener {
                samsung = !samsung
                text = if (samsung) "Телевизор: Samsung" else "Телевизор: LG"
            }
        })

        screen.addView(Button(this).apply {
            text = "Выключить по Wi-Fi"
            setOnClickListener { wifiOff() }
        })

        for ((name, samsungCode, lgCode) in buttons) {
            screen.addView(Button(this).apply {
                text = name
                setOnClickListener { send(if (samsung) samsungCode else lgCode) }
            })
        }

        setContentView(ScrollView(this).apply { addView(screen) })
    }

    private fun send(command: Int) {
        val ir = getSystemService(CONSUMER_IR_SERVICE) as? ConsumerIrManager
        if (ir == null || !ir.hasIrEmitter()) {
            Toast.makeText(this, "ИК-порт не найден", Toast.LENGTH_SHORT).show()
            return
        }

        val address = if (samsung) 0x07 else 0x04
        val second = if (samsung) address else address xor 0xFF
        val bytes = listOf(address, second, command, command xor 0xFF)

        // Стартовый импульс
        val signal = mutableListOf(if (samsung) 4500 else 9000, 4500)
        for (byte in bytes) {
            for (bit in 0 until 8) {
                signal.add(560)
                signal.add(if ((byte shr bit) and 1 == 1) 1690 else 560)
            }
        }
        signal.add(560) // Конечный импульс

        ir.transmit(38000, signal.toIntArray())
    }
}
