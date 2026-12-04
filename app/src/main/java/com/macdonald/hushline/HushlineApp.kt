package com.macdonald.hushline

import android.app.Application
import com.macdonald.hushline.data.HushlineDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class HushlineApp : Application() {
    /** Outlives the screening service, which Android may destroy as soon as a call is answered for. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val dao by lazy { HushlineDatabase.open(this).dao() }
}
