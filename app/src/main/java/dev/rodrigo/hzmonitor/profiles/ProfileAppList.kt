package dev.rodrigo.hzmonitor.profiles

data class ProfileAppGroups(val configured: List<ProfileApp>, val others: List<ProfileApp>)

object ProfileAppList {
    /** The catalog is already locale-sorted. Preserve that order within both groups. */
    fun group(apps: List<ProfileApp>, configuredPackages: Set<String>, query: String): ProfileAppGroups {
        val matches = apps.filter { it.matches(query) }
        val (configured, others) = matches.partition { it.packageName in configuredPackages }
        return ProfileAppGroups(configured, others)
    }
}
