package ir.mycoder.app

import android.app.Application
import ir.mycoder.app.di.ServiceLocator

class MyCoderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
    }
}
