package com.aistudio.sentinelshield.prosec.telemetry

import android.content.Context
import com.aistudio.sentinelshield.prosec.model.CellularSnapshot

/**
 * Delegate collector wrapping CellularRepository.
 */
class CellularCollector(private val context: Context) {
    private val repository = CellularRepository(context)

    fun collect(): CellularSnapshot {
        return repository.getCellularSnapshot()
    }
}
