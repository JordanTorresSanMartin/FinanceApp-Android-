package com.example.financeapp

import android.app.Application
import com.example.financeapp.notifications.DueAlerts
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class FinanceApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        com.example.financeapp.util.PrivacyMode.init(this)
        com.example.financeapp.util.AmoledMode.init(this)
        DueAlerts.schedule(this) // idempotente (KEEP)
        com.example.financeapp.notifications.SmartAlerts.schedule(this)
    }
}
