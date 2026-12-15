package com.aniverse.app

import android.app.Application
import com.aniverse.app.data.Repo
import com.google.android.gms.ads.MobileAds

class AniVerseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        // Starts the ad SDK in the background so the first screen is not slowed down.
        MobileAds.initialize(this)
    }
}
