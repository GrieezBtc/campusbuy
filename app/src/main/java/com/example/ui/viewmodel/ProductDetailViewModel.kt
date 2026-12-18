package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.CampusBuyRepository
import com.example.data.model.Product
import com.example.data.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ProductDetailViewModel(
    repository: CampusBuyRepository,
    productId: String
) : ViewModel() {

    private companion object {
        const val TAG = "ProductDetailVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    val productState: StateFlow<UiState<Product?>> = repository.observeProduct(productId)
        .map<Product?, UiState<Product?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing product $productId", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load product"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )
}
