package com.gian.spechrecognitionprueba

import android.app.Application
import android.content.pm.ApplicationInfo
import com.gian.spechrecognitionprueba.live.GeminiLiveTranscriber
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.initialize

class SpeechRecognitionApp : Application() {

    val geminiLiveTranscriber: GeminiLiveTranscriber by lazy {
        GeminiLiveTranscriber()
    }

    override fun onCreate() {
        super.onCreate()
        Firebase.initialize(context = this)

        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (isDebuggable) {
            Firebase.appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance(),
            )
        }
    }
}
