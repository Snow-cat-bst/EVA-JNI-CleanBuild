package com.eva.companion

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class MainActivity : Activity() {

    external fun nativeGetStatus(): String
    external fun nativeLoadModel(modelPath: String): String
    external fun nativeUnloadModel(): Unit
    external fun nativeGetChatTemplate(): String

    companion object {
        init {
            System.loadLibrary("eva_native")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val welcome = TextView(this).apply {
            text = "E-VA\n\n妳好，我是 E-VA。\n\n${nativeGetStatus()}"
            textSize = 22f
            gravity = Gravity.CENTER
        }

        setContentView(welcome)
    }
}
