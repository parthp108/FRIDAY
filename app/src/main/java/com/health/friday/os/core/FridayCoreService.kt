package com.health.friday.os.core

import android.app.Service
import android.content.Intent
import android.hardware.HardwareBuffer
import android.os.IBinder
import android.util.Log
import com.health.friday.os.ipc.IFridayCoreOrchestrator
import java.util.concurrent.atomic.AtomicReference

data class CoreScreenContextSnapshot(
    val packageName: String = "",
    val domHash: String = "",
    val layoutHierarchy: String = "",
    val updatedAtMs: Long = 0L,
    val lastScreenshotPackage: String? = null
)

class FridayCoreService : Service() {

    companion object {
        private const val TAG = "FRIDAY_CORE_SERVICE"
        private val latestSnapshot = AtomicReference(CoreScreenContextSnapshot())

        fun getLatestSnapshot(): CoreScreenContextSnapshot = latestSnapshot.get()
    }

    private val binder = object : IFridayCoreOrchestrator.Stub() {
        override fun pushScreenContext(
            packageName: String?,
            domHash: String?,
            layoutHierarchy: String?
        ) {
            latestSnapshot.updateAndGet { current ->
                current.copy(
                    packageName = packageName.orEmpty(),
                    domHash = domHash.orEmpty(),
                    layoutHierarchy = layoutHierarchy.orEmpty().take(8_192),
                    updatedAtMs = System.currentTimeMillis()
                )
            }
        }

        override fun pushSemanticScreenshot(buffer: HardwareBuffer?, packageName: String?) {
            runCatching { buffer?.close() }
            latestSnapshot.updateAndGet { current ->
                current.copy(
                    lastScreenshotPackage = packageName,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
        }

        override fun ping(): Boolean = true
    }

    override fun onBind(intent: Intent?): IBinder {
        Log.i(TAG, "Bound to :core_orchestrator IFridayCoreOrchestrator binder")
        return binder
    }
}
