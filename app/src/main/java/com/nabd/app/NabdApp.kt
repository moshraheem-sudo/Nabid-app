package com.nabd.app

import android.app.Application
import com.google.firebase.FirebaseApp
import com.nabd.app.data.NabdFirebaseRepository
import com.nabd.app.data.NabdRepository
import com.nabd.app.download.NabdNotifier

class NabdApp : Application() {
    lateinit var repository: NabdRepository
        private set

    lateinit var firebaseRepository: NabdFirebaseRepository
        private set

    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }
        repository = NabdRepository(this)
        firebaseRepository = NabdFirebaseRepository(this)
        NabdNotifier.ensureChannels(this)
    }
}
