package com.glancemap.glancemapcompanionapp.map.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

internal class PhoneMapSearchViewModel(
    search: suspend (PhoneMapSearchRequest, (PhoneMapSearchReply) -> Unit) -> PhoneMapSearchReply,
) : ViewModel() {
    val controller = PhoneMapSearchController(viewModelScope, search)

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    PhoneMapSearchViewModel(PhoneMapSearchRepository(checkNotNull(this[APPLICATION_KEY]))::search)
                }
            }
    }
}
