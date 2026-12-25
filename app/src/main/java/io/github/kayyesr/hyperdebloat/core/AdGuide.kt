package io.github.kayyesr.hyperdebloat.core

/** One screen to try opening: an intent action, or an app's own screen. With neither, the app itself is opened. */
data class AdTarget(val pkg: String, val activity: String = "", val action: String = "")

/**
 * One stop in the "Turn off ads" walkthrough. HyperDebloat opens the screen; the user flips the switch.
 * [targets] are tried in order, so a screen that moved in another HyperOS version falls back to the app or Settings.
 */
data class AdStep(
    val id: String,
    val title: String,
    /** Shown only when one of these is installed. Empty = always. */
    val packages: List<String>,
    /** What to do once the screen is open. */
    val doThis: List<String>,
    /** How to get there by hand, if the wrong screen opens. */
    val path: String,
    val targets: List<AdTarget>,
    val note: String = "",
)

/** The list of ad settings on HyperOS, and which of them apply to this phone. */
object AdGuide {
    const val MSA = "com.miui.msa.global"
    private const val SETTINGS = "com.android.settings"
    private const val GMS = "com.google.android.gms"
    private const val LAUNCHER = "com.mi.android.globallauncher"
    private const val HOME = "com.miui.home"

    val ALL = listOf(
        AdStep("msa", "Xiaomi ad service (msa)", listOf(MSA),
            listOf("Open Authorization & revocation.", "Turn off msa.", "Wait 10 seconds, then tap Revoke."),
            "Settings › Fingerprints, face data & screen lock › Authorization & revocation",
            listOf(AdTarget(SETTINGS, action = "miui.intent.action.SECURITY_AND_PRIVACY_SETTINGS")),
            note = "If it says it couldn't revoke, turn on mobile data and try again."),
        AdStep("personal", "Personalised ads", emptyList(),
            listOf("Turn off Personalised ad recommendations."),
            "Settings › Fingerprints, face data & screen lock › Privacy › Ad services",
            listOf(AdTarget(SETTINGS, activity = "com.android.settings.ad.AdServiceSettings"),
                AdTarget(SETTINGS, action = "miui.intent.action.SECURITY_AND_PRIVACY_SETTINGS"))),
        AdStep("usage", "Usage data", emptyList(),
            listOf("Turn off Usage & diagnostics.", "Go back and turn off User Experience Program too, if it is listed."),
            "Settings › Fingerprints, face data & screen lock › Privacy",
            listOf(AdTarget(SETTINGS, activity = "com.android.settings.UsageAndDiagnosticsActivity"),
                AdTarget(SETTINGS, action = "miui.intent.action.SECURITY_AND_PRIVACY_SETTINGS"))),
        AdStep("google", "Google ads", listOf(GMS),
            listOf("Tap Delete advertising ID and confirm.",
                "If Ads privacy is listed, turn off Ad topics, App-suggested ads and Ad measurement."),
            "Settings › Google › All services › Ads",
            listOf(AdTarget(GMS, action = "com.google.android.gms.settings.ADS_PRIVACY"))),
        AdStep("security", "Security app", listOf("com.miui.securitycenter"),
            listOf("Turn off Receive recommendations."),
            "Security › gear icon (top right)",
            listOf(AdTarget("com.miui.securitycenter", action = "com.miui.securitycenter.action.SECURITYCENTER_SETTINGS"),
                AdTarget("com.miui.securitycenter"))),
        AdStep("cleaner", "Cleaner", listOf("com.miui.cleaner"),
            listOf("Turn off Receive recommendations."),
            "Security › Cleaner › gear icon (top right)",
            listOf(AdTarget("com.miui.cleaner", action = "com.miui.securitycenter.action.GARBAGE_CLEANUP_SETTINGS"),
                AdTarget("com.miui.cleaner"))),
        AdStep("downloads", "Downloads", listOf("com.android.providers.downloads.ui"),
            listOf("Tap ⋮ (top right), then Settings.", "Turn off Show ads."),
            "Downloads › ⋮ › Settings",
            listOf(AdTarget("com.android.providers.downloads.ui", activity = "com.android.providers.downloads.ui.DownloadList"),
                AdTarget("com.android.providers.downloads.ui"))),
        AdStep("browser", "Mi Browser", listOf("com.mi.globalbrowser"),
            listOf("Tap Profile, then the settings icon.", "Advanced: turn off Show ads.",
                "Privacy & security: turn off Personalised services."),
            "Mi Browser › Profile › Settings",
            listOf(AdTarget("com.mi.globalbrowser"))),
        AdStep("music", "Mi Music", listOf("com.miui.player"),
            listOf("Open Settings from the menu or Profile.",
                "Advanced settings: turn off Show ads and every recommendations switch."),
            "Music › Profile › Settings › Advanced settings",
            listOf(AdTarget("com.miui.player"))),
        AdStep("video", "Mi Video", listOf("com.miui.videoplayer"),
            listOf("Tap Profile, then Settings.", "Turn off Personalised recommendations."),
            "Mi Video › Profile › Settings",
            listOf(AdTarget("com.miui.videoplayer")),
            note = "This switch is reported to turn itself back on after 90 days."),
        AdStep("themes", "Themes", listOf("com.android.thememanager"),
            listOf("Tap the account icon, then Settings.", "Turn off Show ads and Personalised recommendations."),
            "Themes › Account › Settings",
            listOf(AdTarget("com.android.thememanager"))),
        AdStep("vault", "App Vault (left of the home screen)", listOf("com.mi.globalminusscreen"),
            listOf("Turn off App suggestions and Ads, wherever they are listed."),
            "Swipe right on the home screen › settings icon",
            listOf(AdTarget("com.mi.globalminusscreen", action = "com.mi.globalminusscreen.action.LAUNCHER_PERSONAL_ASSISTANT_SETTING"),
                AdTarget("com.mi.globalminusscreen", activity = "com.mi.globalminusscreen.settings.AppVaultSettingActivity"))),
        AdStep("drawer", "App drawer", listOf(LAUNCHER, HOME),
            listOf("Turn off App suggestions."),
            "Settings › Home screen › App drawer",
            listOf(AdTarget(LAUNCHER, action = "com.miui.home.action.ALL_APPS_SETTINGS"),
                AdTarget(HOME, action = "com.miui.home.action.ALL_APPS_SETTINGS"),
                AdTarget(LAUNCHER, action = "com.mi.android.globallauncher.Setting"),
                AdTarget(HOME, action = "com.miui.home.Setting"))),
        AdStep("lockscreen", "Lock screen pictures", listOf("com.miui.android.fashiongallery", "com.mfashiongallery.emag", "com.glance.internet"),
            listOf("Open Wallpaper Carousel or Glance.", "Turn it off."),
            "Settings › Lock screen",
            listOf(AdTarget(SETTINGS, action = "android.settings.LOCK_SCREEN_SETTINGS"))),
    )

    /** The steps that apply to this phone. */
    fun steps(installed: (String) -> Boolean): List<AdStep> =
        ALL.filter { s -> s.packages.isEmpty() || s.packages.any(installed) }
}
