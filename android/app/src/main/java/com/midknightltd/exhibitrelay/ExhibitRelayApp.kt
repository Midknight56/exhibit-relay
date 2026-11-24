package com.midknightltd.exhibitrelay

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.logic.Shared
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class ExhibitRelayApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    var core: Core? = null
    var firebaseEnabled: Boolean = false
        private set

    override fun onCreate() {
        super.onCreate()
        Shared.reader = { path -> assets.open("shared/$path").use { it.readBytes().toString(Charsets.UTF_8) } }
        Shared.bytesReader = { path -> assets.open("shared/$path").use { it.readBytes() } }
        Shared.lister = { path -> assets.list("shared/$path").orEmpty().toList() }
        firebaseEnabled = FirebaseApp.initializeApp(this) != null
        if (!firebaseEnabled) Log.i("ExhibitRelay", "Firebase is off: no project configuration")
    }
}
