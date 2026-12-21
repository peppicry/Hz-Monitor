package dev.rodrigo.hzmonitor.display

import dev.rodrigo.hzmonitor.model.DisplaySnapshot
import dev.rodrigo.hzmonitor.util.RateFormat

object DisplayRates {
    // Controls must not offer a frequency available only at another resolution.
    fun available(snapshot: DisplaySnapshot?): List<Float> {
        if (snapshot == null) return emptyList()
        val active = snapshot.activeMode
        return snapshot.supportedModes
            .filter { it.width == active.width && it.height == active.height }
            .mapNotNull { RateFormat.valid(it.refreshRate) }
            .distinctBy { RateFormat.number(it) }
            .sortedDescending()
    }
}
