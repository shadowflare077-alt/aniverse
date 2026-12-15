package com.aniverse.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniverse.app.data.Monetization
import com.aniverse.app.data.Repo
import com.aniverse.app.ui.theme.AniMuted
import com.aniverse.app.ui.theme.AniOrange
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * Banner ad slot. It hides itself for premium users and when ads are turned off.
 * If the ad cannot load (no internet, no fill), a house note takes its place so the
 * layout does not jump.
 */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    val session by Repo.session.state.collectAsStateWithLifecycle()
    if (!Monetization.ADS_ENABLED || session.isSupporter) return

    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "ADVERTISEMENT",
            color = AniMuted.copy(alpha = 0.7f),
            fontSize = 9.sp,
            letterSpacing = 1.sp,
        )
        if (failed) {
            Text(
                "Ad free with Premium",
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                color = AniOrange,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            AndroidView(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .width(320.dp)
                    .height(50.dp),
                factory = {
                    AdView(context).apply {
                        setAdSize(AdSize.BANNER)
                        adUnitId = Monetization.adUnitId
                        adListener = object : AdListener() {
                            override fun onAdFailedToLoad(error: LoadAdError) {
                                failed = true
                            }
                        }
                        loadAd(AdRequest.Builder().build())
                    }
                },
            )
        }
    }
}
