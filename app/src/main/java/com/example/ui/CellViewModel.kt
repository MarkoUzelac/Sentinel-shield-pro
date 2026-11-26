package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.CellRepository
import com.example.data.local.SentinelDatabase
import com.example.persistence.AppDatabase
import com.example.persistence.CellEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CellTelemetryUiState {
    data object Loading : CellTelemetryUiState
    data class Success(
        val cells: List<CellEntity>,
        val totalCount: Int,
        val selectedTechnology: String
    ) : CellTelemetryUiState

    data class Error(val message: String) : CellTelemetryUiState
}

/**
 * ViewModel utilizing [CellRepository] to expose reactive, state-backed [StateFlow] streams
 * of captured cellular telemetry data to Jetpack Compose UI screens.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CellViewModel(
    private val cellRepository: CellRepository
) : ViewModel() {

    private val _selectedTechnology = MutableStateFlow(FILTER_ALL)
    val selectedTechnology: StateFlow<String> = _selectedTechnology.asStateFlow()

    val cellTelemetry: StateFlow<List<CellEntity>> = _selectedTechnology
        .flatMapLatest { technology ->
            if (technology == FILTER_ALL) {
                cellRepository.latestTelemetry
            } else {
                cellRepository.observeByTechnology(technology)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val totalCount: StateFlow<Int> = cellRepository.totalCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val uiState: StateFlow<CellTelemetryUiState> = combine(
        cellTelemetry,
        totalCount,
        selectedTechnology
    ) { cells, count, technology ->
        CellTelemetryUiState.Success(
            cells = cells,
            totalCount = count,
            selectedTechnology = technology
        ) as CellTelemetryUiState
    }
        .catch { throwable ->
            emit(CellTelemetryUiState.Error(throwable.message ?: "Unable to observe cellular telemetry"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = CellTelemetryUiState.Loading
        )

    fun selectTechnology(technology: String) {
        _selectedTechnology.value = technology.trim().uppercase().ifEmpty { FILTER_ALL }
    }

    fun recordObservation(entity: CellEntity) {
        viewModelScope.launch {
            cellRepository.insert(entity)
        }
    }

    fun deleteObservation(id: Long) {
        viewModelScope.launch {
            cellRepository.deleteById(id)
        }
    }

    fun clearTelemetry() {
        viewModelScope.launch {
            cellRepository.clearAll()
        }
    }

    companion object {
        const val FILTER_ALL = "ALL"

        fun factory(cellRepository: CellRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(CellViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return CellViewModel(cellRepository) as T
                }
            }

        fun fromContext(context: Context): ViewModelProvider.Factory =
            factory(CellRepository(SentinelDatabase.getInstance(context).persistenceCellDao()))

        fun fromAppDatabase(context: Context): ViewModelProvider.Factory =
            factory(CellRepository.fromDatabase(AppDatabase.getInstance(context)))
    }
}
