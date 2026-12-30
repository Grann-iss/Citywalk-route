package com.citywalk.app.feature.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.citywalk.app.data.RecordingRepository
import com.citywalk.app.data.local.RouteEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class RecordViewModel(private val repository: RecordingRepository) : ViewModel() {
    val active = repository.activeRoute.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val recent = repository.recentRoutes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val selectedId = MutableStateFlow<String?>(null)
    val selected = selectedId.flatMapLatest { id -> if (id == null) flowOf(null) else repository.route(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val points = selectedId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.points(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val liveTrack = selectedId.flatMapLatest { id -> if (id == null) flowOf(null) else repository.liveTrack(id).map { id to it } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val moments = selectedId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.moments(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val media = selectedId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.media(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            repository.activeRoute.collect { route -> if (route != null && selectedId.value != route.id) selectedId.value = route.id }
        }
        viewModelScope.launch {
            repository.recentRoutes.collect { routes -> if (selectedId.value == null) selectedId.value = routes.firstOrNull()?.id }
        }
    }

    fun select(route: RouteEntity) { selectedId.value = route.id }
    fun showActive() { active.value?.let(::select) }
    suspend fun saveMoment(routeId: String, text: String?, imagePath: String?, mark: Boolean) =
        repository.addMoment(routeId, text, imagePath, mark)
}
