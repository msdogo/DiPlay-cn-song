package com.shilapi.xcertplay

import android.content.Context
import android.view.KeyEvent

/**
 * DiYou desktop's small air card (`float_air_fang_control_layout` in com.smg.dydesktop 2.3.0).
 *
 * A long press of the wheel's voice key opens that float, and the driver then uses previous, next
 * and the volume roller on the card itself. While both labels are on screen those keys stay with
 * DiYou. The desktop is usually already in front, so the foreground package is not the signal:
 * the card is the window that shows 温度： and 风量： together. The weather line 车外温度 does not.
 *
 * [readable] is false until a window list has actually been read. An unreadable list keeps the
 * ten-second quiet window after a voice long press, instead of guessing that the card is gone.
 */
internal object DiYouAirCard {
    /** Packages already known for DiYou. 2.3.0, the build this card was read from, is the first. */
    val PACKAGES = setOf(
        "com.smg.dydesktop",
        "com.smg.dydesktop.pro",
        "com.dy.launcher",
        "com.king.dyzm",
        "com.king.diyou",
        "com.byd.diyou",
    )

    const val TEMPERATURE = "温度："
    const val FAN = "风量："

    /** The desktop this default applies to. Other DiYou package names stay off until the driver chooses. */
    const val DEFAULT_HOME_PACKAGE = "com.smg.dydesktop"

    private val AUTO_ON_BEFORE = longArrayOf(3, 0, 0)

    private const val PREFS = "diplay_wheel_map_zoom"
    private const val KEY_ENABLED = "diyou_air_card"

    @Volatile
    var enabled: Boolean = false
        private set

    private var loaded = false

    @Volatile
    var readable: Boolean = false
        private set

    @Volatile
    var cardVisible: Boolean = false
        private set

    /**
     * The driver's saved choice, when there is one. Otherwise on only when the default home is
     * [DEFAULT_HOME_PACKAGE] and that install is older than 3.0.0. A choice is saved only by
     * [setEnabled], so opening DiPlay does not freeze the default.
     */
    fun enabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_ENABLED)) return prefs.getBoolean(KEY_ENABLED, false)
        return defaultsOn(HomeScreenMonitor.defaultHome(context), installedVersion(context))
    }

    /**
     * True for an unset switch when [homePackage] is DiYou's 2.x desktop and [versionName] is
     * below 3.0.0. 3.0.0 itself, a newer build, another launcher, or an unreadable version stays off.
     */
    fun defaultsOn(homePackage: String?, versionName: String?): Boolean =
        homePackage == DEFAULT_HOME_PACKAGE && versionBefore(versionName, AUTO_ON_BEFORE)

    private fun installedVersion(context: Context): String? = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(DEFAULT_HOME_PACKAGE, 0).versionName
    }.getOrNull()

    private fun versionBefore(versionName: String?, cutoff: LongArray): Boolean {
        val parts = versionNumbers(versionName) ?: return false
        val width = maxOf(parts.size, cutoff.size)
        for (i in 0 until width) {
            val have = parts.getOrElse(i) { 0 }
            val need = cutoff.getOrElse(i) { 0 }
            if (have != need) return have < need
        }
        return false
    }

    private fun versionNumbers(versionName: String?): List<Long>? {
        if (versionName.isNullOrBlank()) return null
        val nums = ArrayList<Long>()
        for (match in Regex("\\d+").findAll(versionName)) {
            nums.add(match.value.toLongOrNull() ?: return null)
        }
        return nums.takeIf { it.isNotEmpty() }
    }

    /**
     * Saves [on] and applies it in this process at once. Turning it off stops yielding before the
     * next key. Turning it on asks the wheel service, if it is bound, to look at the card now.
     */
    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, on).apply()
        enabled = on
        loaded = true
        if (!on) cardVisible = false
        WheelKeyService.settingsChanged()
    }

    /** Loads the saved switch once. A later [setEnabled] is not overwritten by a stale read. */
    fun ensureLoaded(context: Context) {
        if (loaded) return
        enabled = enabled(context)
        loaded = true
    }

    /** The prompt is for a service that is neither running nor switched on in system settings. */
    fun needsAccessibilityPrompt(connected: Boolean, enabledInSettings: Boolean): Boolean =
        !connected && !enabledInSettings

    /** True while previous, next and the roller must be left for the air card. */
    fun yieldsWheelKeys(): Boolean = enabled && readable && cardVisible

    /**
     * True when [packageName] is DiYou and [texts] contains both labels, including values such as
     * "温度：21°" and "风量：1". Either label alone is the desktop, not the card.
     */
    fun showsCard(packageName: String?, texts: Iterable<String>): Boolean {
        if (packageName !in PACKAGES) return false
        var temperature = false
        var fan = false
        for (text in texts) {
            val trimmed = text.trim()
            if (trimmed.startsWith(TEMPERATURE)) temperature = true
            if (trimmed.startsWith(FAN)) fan = true
            if (temperature && fan) return true
        }
        return false
    }

    /** Previous, next, or the volume roller (Android's or BYD's). */
    fun yieldsKey(keyCode: Int): Boolean = yieldsWheelKeys() && (
        keyCode == KeyEvent.KEYCODE_MEDIA_NEXT ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS ||
            NavigationWheelKeyPolicy.volumeStep(keyCode) != null
        )

    /** Test seam and the service's window scan. An unreadable scan never claims the card is up. */
    fun update(visible: Boolean, canRead: Boolean) {
        readable = canRead
        cardVisible = canRead && visible
    }

    fun reset() {
        enabled = false
        loaded = false
        readable = false
        cardVisible = false
    }
}
