package com.example.hellocompose.device

import android.content.Context

/** Application context for local device tools. */
object DeviceControl {

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun context(): Context = appContext
}
