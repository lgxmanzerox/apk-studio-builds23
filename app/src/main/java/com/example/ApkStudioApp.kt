package com.example

import android.app.Application
import com.example.workers.NotificationHelper
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

class ApkStudioApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannel(this)
        // Register full BouncyCastle provider cleanly for X.509 certificate generation
        try {
            Security.removeProvider("BC")
            Security.insertProviderAt(BouncyCastleProvider(), 1)
        } catch (_: Exception) {
            // Keep default provider if restricted
        }
    }
}
