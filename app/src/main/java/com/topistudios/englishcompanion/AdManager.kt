package com.topistudios.englishcompanion

import android.app.Activity
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

class AdManager(
    private val activity: Activity,
    private val onRewardedReady: (Boolean) -> Unit
) {

    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var clearCount = 0
    private var lastInterstitialTime = 0L

    companion object {
        private const val INTERSTITIAL_EVERY_N = 3        // every 3rd clear
        private const val MIN_GAP_MS = 3 * 60 * 1000L    // min 3 min between interstitials
    }

    fun initialize() {
        MobileAds.initialize(activity.applicationContext) {
            loadInterstitial()
            loadRewarded()
        }
    }

    private fun loadInterstitial() {
        InterstitialAd.load(
            activity.applicationContext,
            BuildConfig.ADMOB_INTERSTITIAL_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) { interstitialAd = ad }
                override fun onAdFailedToLoad(e: LoadAdError) { interstitialAd = null }
            }
        )
    }

    private fun loadRewarded() {
        onRewardedReady(false)
        RewardedAd.load(
            activity.applicationContext,
            BuildConfig.ADMOB_REWARDED_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    onRewardedReady(true)
                }
                override fun onAdFailedToLoad(e: LoadAdError) {
                    rewardedAd = null
                    onRewardedReady(false)
                }
            }
        )
    }

    // Call when user clears chat. Only shows interstitial at natural break points.
    fun onChatCleared(hasConversation: Boolean, doAfter: () -> Unit) {
        if (!hasConversation) { doAfter(); return }

        clearCount++
        val now = System.currentTimeMillis()
        val shouldShow = clearCount % INTERSTITIAL_EVERY_N == 0
            && now - lastInterstitialTime >= MIN_GAP_MS
            && interstitialAd != null

        if (shouldShow) showInterstitial(doAfter) else doAfter()
    }

    private fun showInterstitial(doAfter: () -> Unit) {
        val ad = interstitialAd ?: run { doAfter(); return }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                lastInterstitialTime = System.currentTimeMillis()
                loadInterstitial()
                doAfter()
            }
            override fun onAdFailedToShowFullScreenContent(e: AdError) {
                interstitialAd = null
                loadInterstitial()
                doAfter()
            }
        }
        ad.show(activity)
    }

    // Always user-initiated — called only when user taps the reward button.
    fun showRewarded(onRewarded: () -> Unit, onDismissed: () -> Unit) {
        val ad = rewardedAd ?: run { onDismissed(); return }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                onRewardedReady(false)
                loadRewarded()
                onDismissed()
            }
            override fun onAdFailedToShowFullScreenContent(e: AdError) {
                rewardedAd = null
                loadRewarded()
                onDismissed()
            }
        }
        ad.show(activity) { onRewarded() }
    }
}
