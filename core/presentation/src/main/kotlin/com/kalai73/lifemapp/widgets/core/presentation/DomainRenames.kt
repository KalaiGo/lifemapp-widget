package com.kalai73.lifemapp.widgets.core.presentation

/**
 * Port of `lifeMappWeb/frontend/src/data/domain-renames.ts`.
 *
 * Filters out retired life domains (e.g. Duty) and superseded default names
 * (11 Immunity→Resiliency, 13 Capability→Mastery, 18 Productivity→Efficacy, 19 Commodities→Property)
 * when an active domain already occupies the same position.
 */
object DomainRenames {
    private val RETIRED_LIFE_DOMAIN_NAMES = setOf("DUTY", "DEBER", "PFLICHT")

    private val DEPRECATED_LIFE_DOMAIN_NAMES = setOf(
        "IMMUNITY", "INMUNITY", "INMUNIDAD", "IMMUNITÄT",
        "CAPABILITY", "CAPACIDAD", "FÄHIGKEIT",
        "PRODUCTIVITY", "PRODUCTIVIDAD", "PRODUKTIVITÄT",
        "COMMODITIES", "BIENES", "GÜTER",
    )

    fun isRetiredLifeDomain(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        return name.trim().uppercase() in RETIRED_LIFE_DOMAIN_NAMES
    }

    fun isDeprecatedLifeDomainName(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        return name.trim().uppercase() in DEPRECATED_LIFE_DOMAIN_NAMES
    }

    fun <T> filterActiveLifeDomains(
        domains: List<T>,
        nameOf: (T) -> String?,
        positionOf: (T) -> Int?,
    ): List<T> {
        val activePositions = mutableSetOf<Int>()
        for (d in domains) {
            val pos = positionOf(d)
            val name = nameOf(d)
            if (pos != null && !isRetiredLifeDomain(name) && !isDeprecatedLifeDomainName(name)) {
                activePositions.add(pos)
            }
        }
        return domains.filter { d ->
            val name = nameOf(d)
            if (isRetiredLifeDomain(name)) return@filter false
            val pos = positionOf(d)
            if (pos != null && isDeprecatedLifeDomainName(name) && pos in activePositions) {
                return@filter false
            }
            true
        }
    }
}
