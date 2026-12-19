package com.hourlynotice.mobile

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable

class DebugVibrationTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pulse = intent.getIntExtra("pulse", -1)
        if (pulse !in setOf(150, 250, 350)) return

        val pending = goAsync()
        Wearable.getNodeClient(context).connectedNodes
            .addOnSuccessListener { nodes ->
                Log.i("OisinVibrationTest", "Connected watch nodes: ${nodes.size}")
                val messages = nodes.map { node ->
                    Wearable.getMessageClient(context).sendMessage(
                        node.id,
                        "/hourly_notice/test",
                        "pulse_$pulse".toByteArray(),
                    ).addOnSuccessListener {
                        Log.i("OisinVibrationTest", "Sent $pulse ms test to ${node.displayName}")
                    }.addOnFailureListener { error ->
                        Log.e("OisinVibrationTest", "Failed to send test to ${node.displayName}", error)
                    }
                }
                Tasks.whenAllComplete(messages).addOnCompleteListener { pending.finish() }
            }
            .addOnFailureListener { error ->
                Log.e("OisinVibrationTest", "Could not find connected watch nodes", error)
                pending.finish()
            }
    }
}
