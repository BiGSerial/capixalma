package br.com.capixalma

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import br.com.capixalma.ui.CapixalmaShell
import br.com.capixalma.ui.theme.CapixalmaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CapixalmaTheme {
                CapixalmaShell()
            }
        }
    }
}
