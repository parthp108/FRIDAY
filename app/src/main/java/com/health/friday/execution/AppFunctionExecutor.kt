package com.health.friday.execution

import android.content.Context
import android.util.Log
import com.health.friday.router.AppFunctionBridge

class AppFunctionExecutor(
    private val context: Context,
    private val bridge: AppFunctionBridge = AppFunctionBridge(context)
) {

    companion object {
        private const val TAG = "AppFunctionExecutor"
    }

    /**
     * Tier 1: Executes system or app-exposed AppFunctions (Android 16+ AppFunctionManager).
     */
    suspend fun executeAppFunction(request: ExecutionRequest): ExecutionResult {
        return try {
            Log.i(TAG, "Attempting Tier 1 AppFunction execution: ${request.actionName} in ${request.packageName}")
            val params = buildMap<String, String> {
                putAll(request.queryParams)
                if (!request.textPayload.isNullOrBlank()) {
                    put("body", request.textPayload)
                }
            }
            val executed = bridge.tryExecuteAppFunction(
                targetPackage = request.packageName,
                functionIdentifier = request.actionName,
                stringParams = params
            )
            if (executed) {
                ExecutionResult(
                    true,
                    ExecutionTier.TIER_1_APP_FUNCTIONS,
                    "Executed AppFunction ${request.actionName} on ${request.packageName}."
                )
            } else {
                ExecutionResult(
                    false,
                    ExecutionTier.TIER_1_APP_FUNCTIONS,
                    "AppFunction ${request.actionName} not available for ${request.packageName}; falling through."
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Tier 1 AppFunction execution failed", e)
            ExecutionResult(false, ExecutionTier.TIER_1_APP_FUNCTIONS, e.message ?: "Unknown error")
        }
    }
}
