package com.health.friday.ai

data class AiToolParameter(
    val name: String,
    val description: String,
    val required: Boolean = false
)

sealed class AiToolOutcome {
    abstract val message: String

    data class Success(
        override val message: String,
        val data: Map<String, String> = emptyMap()
    ) : AiToolOutcome()

    data class Skipped(
        override val message: String
    ) : AiToolOutcome()

    data class Failure(
        override val message: String,
        val retryable: Boolean = false
    ) : AiToolOutcome()

    companion object {
        fun fromLegacyString(result: String): AiToolOutcome {
            val trimmed = result.trim()
            return when {
                trimmed.startsWith("FAILED:", ignoreCase = true) ->
                    Failure(trimmed.removePrefix("FAILED:").trim().ifEmpty { trimmed })
                trimmed.startsWith("SKIPPED:", ignoreCase = true) ->
                    Skipped(trimmed.removePrefix("SKIPPED:").trim().ifEmpty { trimmed })
                trimmed.startsWith("Nothing logged", ignoreCase = true) ||
                    trimmed.startsWith("No food", ignoreCase = true) ||
                    trimmed.startsWith("I couldn't", ignoreCase = true) ->
                    Failure(trimmed)
                else -> Success(result)
            }
        }
    }
}

interface AiTool {

    val name: String

    val description: String

    // All parameters are passed as strings.
    val parameters: List<AiToolParameter>
        get() = emptyList()

    suspend fun execute(
        arguments: Map<String, String>
    ): String

    suspend fun executeTyped(
        arguments: Map<String, String>
    ): AiToolOutcome = AiToolOutcome.fromLegacyString(execute(arguments))
}