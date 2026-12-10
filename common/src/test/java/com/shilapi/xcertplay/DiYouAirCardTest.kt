package com.shilapi.xcertplay

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import org.robolectric.Shadows.shadowOf
import com.shilapi.xcertplay.airplay.AirPlaySession
import com.shilapi.xcertplay.airplay.CarPlayMediaButton
import com.shilapi.xcertplay.hud.BydCarPlayCall
import com.shilapi.xcertplay.orchestration.CarPlayController
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * DiYou's air card (the float that says 温度 and 风量) keeps the wheel's track keys and roller.
 * DiPlay takes them again only after that card is gone. When the windows cannot be read, the
 * ten-second quiet window after a voice long press stays as it is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
@LooperMode(LooperMode.Mode.PAUSED)
class DiYouAirCardTest {
    private lateinit var host: CarPlayHostActivity
    private lateinit var controller: CarPlayController
    private lateinit var service: WheelKeyService

    @Before fun setUp() {
        BydCarPlayCall.end()
        CarPlayBackgroundSession.clear()
        ExtraWheelKey.resetQuiet()
        DiYouAirCard.reset()
        host = Robolectric.buildActivity(CarPlayHostActivity::class.java).get()
        host.getSharedPreferences("diplay_wheel_map_zoom", Context.MODE_PRIVATE).edit().clear().commit()
        host.getSharedPreferences("xcertplay_airplay", Context.MODE_PRIVATE).edit().clear().commit()
        host.getSystemService(AudioManager::class.java).mode = AudioManager.MODE_NORMAL
        controller = mock(CarPlayController::class.java)
        `when`(controller.sendMediaButton(anyInt())).thenReturn(true)
        set("controller", controller)
        set("activeAirPlaySession", mock(AirPlaySession::class.java))
        service = Robolectric.buildService(WheelKeyService::class.java).create().get()
        service.getSharedPreferences("diplay_wheel_map_zoom", Context.MODE_PRIVATE).edit().clear().commit()
        service.getSharedPreferences("diplay_navigation_wheel", Context.MODE_PRIVATE).edit().clear().commit()
        service.mapRoute = { "map" }
        service.session = { "phone" }
        WheelZoomSettings.setEnabled(service, true)
        DiYouAirCard.setEnabled(service, true)
        WheelZoomSettings.assign(service, WheelZoomSettings.Role.MODE, WheelKey(KeyEvent.KEYCODE_F1, 0, "?"))
        WheelZoomSettings.assign(service, WheelZoomSettings.Role.ZOOM_IN, WheelKey.of(KeyEvent(KeyEvent.ACTION_DOWN, 291)))
        WheelZoomSettings.assign(service, WheelZoomSettings.Role.ZOOM_OUT, WheelKey.of(KeyEvent(KeyEvent.ACTION_DOWN, 292)))
        service.javaClass.getDeclaredMethod("onServiceConnected").apply { isAccessible = true }.invoke(service)
    }

    @After fun tearDown() {
        DiYouAirCard.reset()
        ExtraWheelKey.resetQuiet()
        service.onDestroy()
        CarPlayMediaKeys::class.java.getDeclaredField("controller").apply { isAccessible = true }
            .set(CarPlayMediaKeys, null)
        for (name in listOf("teardownExecutor", "airPlayCommandExecutor")) {
            (host.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(host) as ExecutorService).shutdownNow()
        }
        (host.javaClass.getDeclaredField("mainHandler").apply { isAccessible = true }.get(host) as Handler)
            .removeCallbacksAndMessages(null)
        BydCarPlayCall.end()
        CarPlayBackgroundSession.clear()
    }

    @Test fun anUnsetSwitchTurnsOnOnlyForDiYouBefore3() {
        assertTrue(DiYouAirCard.defaultsOn("com.smg.dydesktop", "2.3.0"))
        assertTrue(DiYouAirCard.defaultsOn("com.smg.dydesktop", "V2.9.9"))
        assertTrue(DiYouAirCard.defaultsOn("com.smg.dydesktop", "2"))
        assertFalse(DiYouAirCard.defaultsOn("com.smg.dydesktop", "3.0.0"))
        assertFalse(DiYouAirCard.defaultsOn("com.smg.dydesktop", "3.0.1"))
        assertFalse(DiYouAirCard.defaultsOn("com.smg.dydesktop", "3"))
        assertFalse(DiYouAirCard.defaultsOn("com.smg.dydesktop.pro", "2.3.0"))
        assertFalse(DiYouAirCard.defaultsOn("com.android.launcher3", "2.3.0"))
        assertFalse(DiYouAirCard.defaultsOn(null, "2.3.0"))
        assertFalse(DiYouAirCard.defaultsOn("com.smg.dydesktop", null))
        assertFalse(DiYouAirCard.defaultsOn("com.smg.dydesktop", "not-a-version"))
    }

    @Test fun openingDiPlayKeepsTheDiYouDefaultUntilTheDriverSavesOne() {
        val prefs = service.getSharedPreferences("diplay_wheel_map_zoom", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        DiYouAirCard.reset()
        installDiYouHome("2.3.0")
        assertTrue(DiYouAirCard.enabled(service))
        assertFalse(prefs.contains("diyou_air_card"))
        DiYouAirCard.ensureLoaded(service)
        assertTrue(DiYouAirCard.enabled)

        prefs.edit().clear().commit()
        DiYouAirCard.reset()
        installDiYouHome("3.0.0")
        assertFalse(DiYouAirCard.enabled(service))

        installDiYouHome("2.3.0")
        DiYouAirCard.setEnabled(service, false)
        assertFalse(DiYouAirCard.enabled(service))
        DiYouAirCard.setEnabled(service, true)
        installDiYouHome("3.1.0")
        assertTrue(DiYouAirCard.enabled(service))
    }

    private fun installDiYouHome(versionName: String) {
        val packageName = "com.smg.dydesktop"
        shadowOf(service.packageManager).installPackage(PackageInfo().apply {
            this.packageName = packageName
            this.versionName = versionName
        })
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        shadowOf(service.packageManager).addResolveInfoForIntent(home, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                this.packageName = packageName
                name = "com.smg.dydesktop.Home"
            }
        })
    }

    @Test fun theSwitchIsOffUntilTheDriverTurnsItOn() {
        service.getSharedPreferences("diplay_wheel_map_zoom", Context.MODE_PRIVATE).edit().clear().commit()
        DiYouAirCard.reset()
        assertFalse(DiYouAirCard.enabled(service))
        DiYouAirCard.setEnabled(service, false)
        DiYouAirCard.update(visible = true, canRead = true)
        host.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT))
        verify(controller).sendMediaButton(CarPlayMediaButton.NEXT)
        assertFalse(DiYouAirCard.needsAccessibilityPrompt(connected = true, enabledInSettings = false))
        assertTrue(DiYouAirCard.needsAccessibilityPrompt(connected = false, enabledInSettings = false))
        assertFalse(DiYouAirCard.needsAccessibilityPrompt(connected = false, enabledInSettings = true))
    }

    @Test fun theAirCardIsTheFloatThatShowsTemperatureAndFanTogether() {
        val pkg = "com.smg.dydesktop"
        assertTrue(DiYouAirCard.showsCard(pkg, listOf("温度：21°", "风量：1")))
        assertFalse(DiYouAirCard.showsCard(pkg, listOf("温度：21°")))
        assertFalse(DiYouAirCard.showsCard(pkg, listOf("车外温度 19°", "风量：1")))
        assertFalse(DiYouAirCard.showsCard("com.byd.vrassistant", listOf("温度：21°", "风量：1")))
    }

    @Test fun theOpenCardLeavesTrackKeysAndTheRollerWithDiYou() {
        turnZoomOn()
        DiYouAirCard.update(visible = true, canRead = true)

        assertFalse(serviceKey(KeyEvent.KEYCODE_MEDIA_NEXT, true))
        assertFalse(serviceKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, true))
        assertFalse(serviceKey(291, true))
        assertFalse(serviceKey(292, true))
        // Play/pause is still kept by the accessibility filter.
        assertTrue(serviceKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, true))

        assertFalse(host.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT)))
        verify(controller, never()).sendMediaButton(anyInt())
    }

    @Test fun theCardClosingHandsThoseKeysBackAtOnce() {
        DiYouAirCard.update(visible = true, canRead = true)
        ExtraWheelKey.openSiriQuiet()
        DiYouAirCard.update(visible = false, canRead = true)

        host.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT))
        verify(controller).sendMediaButton(CarPlayMediaButton.NEXT)

        turnZoomOn()
        assertTrue(serviceKey(291, true))
    }

    @Test fun anUnreadableDesktopKeepsTheTenSecondQuietWindow() {
        ExtraWheelKey.openSiriQuiet()
        DiYouAirCard.update(visible = false, canRead = false)
        host.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT))
        verify(controller, never()).sendMediaButton(anyInt())
    }

    @Test fun theMediaSessionDoesNotChangeTrackWhileTheCardIsOpen() {
        CarPlayMediaKeys::class.java.getDeclaredField("controller").apply { isAccessible = true }
            .set(CarPlayMediaKeys, controller)
        DiYouAirCard.update(visible = true, canRead = true)
        CarPlayMediaKeys.onExternalMediaKey(CarPlayMediaButton.NEXT)
        verify(controller, never()).sendMediaButton(anyInt())
        CarPlayMediaKeys.onExternalMediaKey(CarPlayMediaButton.PLAY_PAUSE)
        verify(controller).sendMediaButton(CarPlayMediaButton.PLAY_PAUSE)
    }

    @Test fun airCardScanRunsOffTheMainThread() {
        val ranOnMain = AtomicBoolean(true)
        val latch = CountDownLatch(1)
        val diYouRoot = mockNode("com.smg.dydesktop", children = listOf(
            mockNode("com.smg.dydesktop", text = "温度：21°"),
            mockNode("com.smg.dydesktop", text = "风量：2"),
        ))
        val window = mockWindow(diYouRoot)
        service.airCardWindows = {
            ranOnMain.set(Looper.myLooper() == Looper.getMainLooper())
            latch.countDown()
            listOf(window)
        }
        val event = mockEvent(AccessibilityEvent.TYPE_WINDOWS_CHANGED, null)
        service.onAccessibilityEvent(event)
        // Must not scan synchronously on the main thread.
        assertEquals(1, latch.count)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(WheelKeyService.AIR_CARD_DEBOUNCE_MILLIS))
        assertTrue(latch.await(3, TimeUnit.SECONDS))
        assertFalse("window scan must run off the main thread", ranOnMain.get())
        // Wait briefly for DiYouAirCard.update after latch countdown.
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (!DiYouAirCard.cardVisible && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue(DiYouAirCard.readable)
        assertTrue(DiYouAirCard.cardVisible)
    }

    @Test fun nonDiYouWindowsAreNotTraversedAndWindowsAreRecycled() {
        service.airCardExecutor = Executor { it.run() }
        val ownRoot = mockNode("com.diplay.song", text = "DiPlay Settings")
        `when`(ownRoot.childCount).thenReturn(5)
        val systemRoot = mockNode("com.android.systemui", text = "StatusBar")
        `when`(systemRoot.childCount).thenReturn(3)
        val ownWindow = mockWindow(ownRoot)
        val systemWindow = mockWindow(systemRoot)
        service.airCardWindows = { listOf(ownWindow, systemWindow) }

        service.onAccessibilityEvent(mockEvent(AccessibilityEvent.TYPE_WINDOWS_CHANGED, null))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(WheelKeyService.AIR_CARD_DEBOUNCE_MILLIS))

        verify(ownRoot, never()).getChild(anyInt())
        verify(systemRoot, never()).getChild(anyInt())
        @Suppress("DEPRECATION")
        verify(ownRoot).recycle()
        @Suppress("DEPRECATION")
        verify(systemRoot).recycle()
        @Suppress("DEPRECATION")
        verify(ownWindow).recycle()
        @Suppress("DEPRECATION")
        verify(systemWindow).recycle()
        assertTrue(DiYouAirCard.readable)
        assertFalse(DiYouAirCard.cardVisible)
    }

    @Test fun nonDiYouWindowStateChangesSkipScanUntilCardIsVisible() {
        val scans = AtomicInteger(0)
        service.airCardExecutor = Executor { it.run() }
        service.airCardWindows = {
            scans.incrementAndGet()
            emptyList()
        }
        // Flush the initial scan posted by onServiceConnected in setUp.
        shadowOf(Looper.getMainLooper()).idle()
        scans.set(0)

        // Clicking around inside DiPlay while card is closed must not trigger scans.
        service.onAccessibilityEvent(mockEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, "com.diplay.song"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(WheelKeyService.AIR_CARD_DEBOUNCE_MILLIS))
        assertEquals(0, scans.get())

        // Once the card is visible, a window state change can indicate dismissal and should scan.
        DiYouAirCard.update(visible = true, canRead = true)
        service.onAccessibilityEvent(mockEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, "com.diplay.song"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(WheelKeyService.AIR_CARD_DEBOUNCE_MILLIS))
        assertEquals(1, scans.get())
    }

    @Test fun rapidAccessibilityEventsAreDebouncedIntoASingleScan() {
        val scans = AtomicInteger(0)
        service.airCardExecutor = Executor { it.run() }
        service.airCardWindows = {
            scans.incrementAndGet()
            emptyList()
        }
        shadowOf(Looper.getMainLooper()).idle()
        scans.set(0)

        repeat(5) {
            service.onAccessibilityEvent(mockEvent(AccessibilityEvent.TYPE_WINDOWS_CHANGED, null))
            service.onAccessibilityEvent(mockEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, "com.smg.dydesktop"))
        }
        assertEquals(0, scans.get())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(WheelKeyService.AIR_CARD_DEBOUNCE_MILLIS))
        assertEquals(1, scans.get())
    }

    @Test fun airCardTextsBoundsEmptyNodesAndSurvivesChildErrors() {
        val tempNode = mockNode("com.smg.dydesktop", text = "温度：23°")
        val fanNode = mockNode("com.smg.dydesktop", text = "风量：3")
        val broken = mockNode("com.smg.dydesktop")
        `when`(broken.childCount).thenReturn(3)
        `when`(broken.getChild(0)).thenThrow(IllegalStateException("stale node"))
        `when`(broken.getChild(1)).thenReturn(tempNode)
        `when`(broken.getChild(2)).thenReturn(fanNode)
        assertTrue(DiYouAirCard.showsCard("com.smg.dydesktop", service.airCardTexts(broken)))

        val visits = AtomicInteger(0)
        val emptyChild = mockNode("com.smg.dydesktop")
        val huge = mock(AccessibilityNodeInfo::class.java)
        `when`(huge.packageName).thenReturn("com.smg.dydesktop")
        `when`(huge.childCount).thenReturn(500)
        `when`(huge.getChild(anyInt())).thenAnswer {
            visits.incrementAndGet()
            emptyChild
        }
        service.airCardTexts(huge)
        assertTrue("visited nodes should be capped, was ${visits.get()}", visits.get() <= 120)
    }

    private fun mockEvent(type: Int, pkg: String?): AccessibilityEvent =
        mock(AccessibilityEvent::class.java).also {
            `when`(it.eventType).thenReturn(type)
            `when`(it.packageName).thenReturn(pkg)
        }

    private fun mockWindow(root: AccessibilityNodeInfo?, type: Int = AccessibilityWindowInfo.TYPE_APPLICATION): AccessibilityWindowInfo =
        mock(AccessibilityWindowInfo::class.java).also {
            `when`(it.type).thenReturn(type)
            `when`(it.root).thenReturn(root)
        }

    private fun mockNode(pkg: String, text: String? = null, children: List<AccessibilityNodeInfo> = emptyList()): AccessibilityNodeInfo =
        mock(AccessibilityNodeInfo::class.java).also { node ->
            `when`(node.packageName).thenReturn(pkg)
            `when`(node.text).thenReturn(text)
            `when`(node.childCount).thenReturn(children.size)
            children.forEachIndexed { idx, child -> `when`(node.getChild(idx)).thenReturn(child) }
        }

    private fun turnZoomOn() {
        assertTrue(serviceKey(KeyEvent.KEYCODE_F1, true))
        assertTrue(serviceKey(KeyEvent.KEYCODE_F1, false))
    }

    private fun serviceKey(code: Int, down: Boolean): Boolean = service.javaClass
        .getDeclaredMethod("onKeyEvent", KeyEvent::class.java).apply { isAccessible = true }
        .invoke(service, KeyEvent(if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, code)) as Boolean

    private fun set(name: String, value: Any?) =
        host.javaClass.getDeclaredField(name).apply { isAccessible = true }.set(host, value)
}
