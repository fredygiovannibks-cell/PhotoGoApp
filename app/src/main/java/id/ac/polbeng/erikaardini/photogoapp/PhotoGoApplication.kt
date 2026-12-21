package id.ac.polbeng.erikaardini.photogoapp

import android.app.Application

class PhotoGoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ApiClient.init(this)
    }
}
