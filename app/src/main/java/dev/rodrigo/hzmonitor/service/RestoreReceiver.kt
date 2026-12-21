package dev.rodrigo.hzmonitor.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.rodrigo.hzmonitor.appGraph

class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED))
            context.appGraph.controller.restoreIfEnabled(intent.action.orEmpty())
    }
}
