package dev.rodrigo.hzmonitor.quicksettings

import dev.rodrigo.hzmonitor.model.ServicePhase
import dev.rodrigo.hzmonitor.model.ServiceState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class TileStartResultTest {
    @Test fun observesFailureReportedAfterTheStartRequestReturns() = runBlocking {
        val state = MutableStateFlow(ServiceState(ServicePhase.STARTING))
        val result = async(start = CoroutineStart.UNDISPATCHED) { awaitMonitorStartResult(state) }
        assertFalse(result.isCompleted)
        state.value = ServiceState(ServicePhase.STOPPING)
        yield()
        assertFalse(result.isCompleted)
        state.value = ServiceState(ServicePhase.ERROR)
        assertEquals(ServicePhase.ERROR, result.await()?.phase)
    }

    @Test fun runningAndManualStopAreTerminalResults() = runBlocking {
        for (phase in listOf(ServicePhase.RUNNING, ServicePhase.STOPPED)) {
            assertEquals(phase, awaitMonitorStartResult(MutableStateFlow(ServiceState(phase)))?.phase)
        }
    }

    @Test fun anUnconfirmedStartHasABoundedWait() = runBlocking {
        assertNull(awaitMonitorStartResult(MutableStateFlow(ServiceState(ServicePhase.STARTING)), 1L))
    }
}
