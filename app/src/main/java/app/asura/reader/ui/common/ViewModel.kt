package app.asura.reader.ui.common

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/**
 * Constructs a ViewModel with plain constructor arguments, keyed so that the same route
 * argument (a chapter, say) gets its own instance.
 */
@Composable
inline fun <reified T : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: () -> T,
): T = viewModel(
    key = key,
    factory = viewModelFactory { initializer<T> { create() } },
)
