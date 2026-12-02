package br.com.pedroflix.tv

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import br.com.pedroflix.tv.ui.MainViewModel
import br.com.pedroflix.tv.ui.MainViewModelFactory
import br.com.pedroflix.tv.ui.PedroflixApp
import br.com.pedroflix.tv.ui.PedroflixTheme

class MainActivity : ComponentActivity() {
    private var playerKeyHandler: ((KeyEvent) -> Boolean)? = null

    internal fun installPlayerKeyHandler(handler: (KeyEvent) -> Boolean) {
        playerKeyHandler = handler
    }

    internal fun removePlayerKeyHandler(handler: (KeyEvent) -> Boolean) {
        if (playerKeyHandler === handler) playerKeyHandler = null
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        playerKeyHandler?.invoke(event) == true || super.dispatchKeyEvent(event)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as PedroflixApplication
        val model = ViewModelProvider(this, MainViewModelFactory(app.repository, app.settings))[MainViewModel::class.java]
        setContent { PedroflixTheme { PedroflixApp(model) } }
    }
}
