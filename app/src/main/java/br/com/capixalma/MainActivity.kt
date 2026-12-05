package br.com.capixalma

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.capixalma.communication.CommunicationViewModel
import br.com.capixalma.ui.CapixalmaRoot

class MainActivity : ComponentActivity() {
    private val viewModel: CommunicationViewModel by viewModels {
        viewModelFactory {
            initializer { (application as CapixalmaApplication).container.newCommunicationViewModel() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CapixalmaApplication).container
        setContent {
            CapixalmaRoot(viewModel = viewModel, container = container)
        }
    }

    override fun onStop() {
        // Ao sair do primeiro plano, grava o rascunho sem esperar o debounce.
        viewModel.flush()
        super.onStop()
    }
}
