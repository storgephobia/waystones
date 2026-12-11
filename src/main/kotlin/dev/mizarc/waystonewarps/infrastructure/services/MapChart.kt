package dev.mizarc.waystonewarps.infrastructure.services

/**
 * What the bStats chart `active_maps` (Advanced Pie) sends: which web map plugin a server runs, or [NONE] for a server
 * that runs none, so the chart shows what server owners prefer, including "no map at all". Pure Kotlin (no bStats
 * types), so it can be unit tested; [Metrics] only wraps the result in the chart.
 *
 * The names are the integrations' display names (`IntegrationRegistry`, the `maps.*` entries); a test keeps [MAPS]
 * in step with that list.
 */
object MapChart {
    /** The slice for a server without a map integration. Keep the spelling: it is the label on the dashboard. */
    const val NONE = "No Map"

    /** Lower-case display names of the map integrations. */
    val MAPS = setOf("bluemap", "dynmap", "squaremap", "pl3xmap")

    /** One slice per running map plugin (value 1 each), or just [NONE] when there is none. */
    fun slices(activeIntegrations: List<String>): Map<String, Int> {
        val maps = activeIntegrations.filter { it.lowercase() in MAPS }.distinct()
        return if (maps.isEmpty()) mapOf(NONE to 1) else maps.associateWith { 1 }
    }
}
