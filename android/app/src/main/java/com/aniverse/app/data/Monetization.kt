package com.aniverse.app.data

/**
 * All the money settings live here.
 *
 * To earn for real:
 *  1. Make an AdMob account, create a banner ad unit, and build with
 *     -PadmobAppId=ca-app-pub-XXXX~YYYY -PadmobBannerUnitId=ca-app-pub-XXXX/ZZZZ
 *     (see android/gradle.properties). Until then the app uses Google's test ads.
 *  2. Replace SUPPORT_UPI_ID with your own UPI ID. That is where premium money goes.
 */
object Monetization {

    /** Show the ad slot. Premium users never see it. */
    const val ADS_ENABLED = true

    /** Bumped when the user opens the ad-free screen; used only for local gating. */
    const val AD_REFRESH_MS = 60_000L

    val adUnitId: String get() = com.aniverse.app.BuildConfig.ADMOB_BANNER_UNIT_ID

    /** TODO: put your real UPI ID here, for example "yourname@okhdfcbank". */
    const val SUPPORT_UPI_ID = "aniverse@upi"
    const val SUPPORT_UPI_NAME = "Brijanime"

    /** Where users write to you about payments. */
    const val SUPPORT_EMAIL = "support@aniverse.app"

    /** Optional web page for premium. Leave empty to hide the button. */
    const val SUPPORT_URL = ""

    data class Plan(val name: String, val priceInr: Int, val note: String)

    val plans = listOf(
        Plan("Monthly", 99, "Ads off for 30 days"),
        Plan("Yearly", 799, "Ads off for 12 months"),
    )

    val benefits = listOf(
        "No banner ads anywhere in the app",
        "Early access to new releases",
        "Help keep the servers running",
    )
}
