package com.chimeragaming.thorboot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlin.concurrent.thread

/** Records the startup time early, before Android's event log drops it. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        thread {
            try {
                BootManager(context.applicationContext).read()
            } finally {
                pending.finish()
            }
        }
    }
}
