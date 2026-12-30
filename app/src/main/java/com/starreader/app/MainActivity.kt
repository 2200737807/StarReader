package com.starreader.app

import android.content.Context
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.starreader.app.data.Store
import com.starreader.app.ui.LocaleHelper.localizedContext
import com.starreader.app.ui.StarReaderApp

class MainActivity : ComponentActivity() {

    private var pageKeyHandler: ((KeyEvent) -> Boolean)? = null

    fun setPageKeyHandler(handler: ((KeyEvent) -> Boolean)?) {
        pageKeyHandler = handler
    }

    override fun attachBaseContext(newBase: Context) {
        Store.init(newBase)
        super.attachBaseContext(localizedContext(newBase, Store.state.settings.language))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(applicationContext)
        setContent {
            StarReaderApp(activity = this)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && pageKeyHandler?.invoke(event) == true) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
