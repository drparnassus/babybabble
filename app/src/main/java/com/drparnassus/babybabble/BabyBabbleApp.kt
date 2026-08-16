package com.drparnassus.babybabble

import android.app.Application
import com.drparnassus.babybabble.data.AppDatabase
import com.drparnassus.babybabble.data.BabyBabbleRepository
import com.drparnassus.babybabble.ingest.IngestNotifications

class BabyBabbleApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val repository: BabyBabbleRepository by lazy { BabyBabbleRepository(this, database) }

    override fun onCreate() {
        super.onCreate()
        IngestNotifications.createChannels(this)
    }
}
