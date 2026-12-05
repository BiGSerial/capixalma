package br.com.capixalma

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode

class CapixalmaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            enableStrictMode()
        }
        container = AppContainer(this)
    }

    // Apenas em builds depuráveis: expõe I/O na main thread e vazamentos cedo.
    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder().detectAll().penaltyLog().build(),
        )
    }
}
