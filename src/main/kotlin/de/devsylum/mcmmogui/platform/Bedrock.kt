package de.devsylum.mcmmogui.platform

import java.lang.reflect.Method
import java.util.UUID

/**
 * Floodgate's API, else Geyser's, by reflection so neither is needed; without both, by the UUIDs Floodgate gives
 * Bedrock players by default (00000000-0000-0000-…).
 */
object Bedrock {

    private val check: ((UUID) -> Boolean)? by lazy { floodgate() ?: geyser() }

    fun isBedrock(id: UUID): Boolean = check?.let { runCatching { it(id) }.getOrNull() } ?: (id.mostSignificantBits == 0L)

    /** Floodgate's prefix for Bedrock names (".Name" on many servers); null without Floodgate. */
    fun namePrefix(): String? = try {
        val api = Class.forName("org.geysermc.floodgate.api.FloodgateApi")
        api.getMethod("getPlayerPrefix").invoke(api.getMethod("getInstance").invoke(null)) as? String
    } catch (_: ReflectiveOperationException) {
        null
    } catch (_: LinkageError) {
        null
    }

    private fun floodgate(): ((UUID) -> Boolean)? = api(
        "org.geysermc.floodgate.api.FloodgateApi", "getInstance", "isFloodgatePlayer",
    )

    private fun geyser(): ((UUID) -> Boolean)? = api(
        "org.geysermc.geyser.api.GeyserApi", "api", "isBedrockPlayer",
    )

    private fun api(type: String, instance: String, query: String): ((UUID) -> Boolean)? = try {
        val api = Class.forName(type)
        val get: Method = api.getMethod(instance)
        val ask: Method = api.getMethod(query, UUID::class.java)
        val check: (UUID) -> Boolean = { id -> ask.invoke(get.invoke(null), id) as Boolean }
        check
    } catch (_: ReflectiveOperationException) {
        null
    } catch (_: LinkageError) {
        null
    }
}
