package com.drparnassus.babybabble

import android.app.Application
import com.drparnassus.babybabble.data.AppDatabase
import com.drparnassus.babybabble.data.BabyBabbleRepository

class BabyBabbleApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val repository: BabyBabbleRepository by lazy { BabyBabbleRepository(database) }
}
