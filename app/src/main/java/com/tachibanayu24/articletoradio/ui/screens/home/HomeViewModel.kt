package com.tachibanayu24.articletoradio.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tachibanayu24.articletoradio.data.entity.Article
import com.tachibanayu24.articletoradio.data.entity.DetailLevel
import com.tachibanayu24.articletoradio.data.repository.ArticleRepository
import com.tachibanayu24.articletoradio.service.ProcessingScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val url: String = "",
    val detailLevel: DetailLevel = DetailLevel.MODERATE,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val showSuccess: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val articleRepository: ArticleRepository,
    private val processingScheduler: ProcessingScheduler
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val pendingCount: StateFlow<Int> = articleRepository.getPendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val articles: StateFlow<List<Article>> = articleRepository.getAllArticles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateUrl(url: String) {
        _uiState.value = _uiState.value.copy(url = url, errorMessage = null)
    }

    fun updateDetailLevel(level: DetailLevel) {
        _uiState.value = _uiState.value.copy(detailLevel = level)
    }

    fun submitUrl() {
        val currentState = _uiState.value
        if (currentState.url.isBlank()) {
            _uiState.value = currentState.copy(errorMessage = "URLを入力してください")
            return
        }

        if (!isValidUrl(currentState.url)) {
            _uiState.value = currentState.copy(errorMessage = "有効なURLを入力してください")
            return
        }

        viewModelScope.launch {
            _uiState.value = currentState.copy(isSubmitting = true)
            try {
                articleRepository.createArticle(currentState.url, currentState.detailLevel)
                processingScheduler.scheduleProcessing()
                _uiState.value = HomeUiState(showSuccess = true)
            } catch (e: Exception) {
                _uiState.value = currentState.copy(
                    isSubmitting = false,
                    errorMessage = "エラーが発生しました: ${e.message}"
                )
            }
        }
    }

    fun dismissSuccess() {
        _uiState.value = _uiState.value.copy(showSuccess = false)
    }

    fun deleteArticle(id: Long) {
        viewModelScope.launch {
            articleRepository.deleteArticle(id)
        }
    }

    private fun isValidUrl(url: String): Boolean {
        return try {
            val pattern = Regex("^https?://.*")
            pattern.matches(url)
        } catch (e: Exception) {
            false
        }
    }
}
