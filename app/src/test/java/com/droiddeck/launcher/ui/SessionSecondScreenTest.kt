package com.droiddeck.launcher.ui

import android.hardware.display.DisplayManager
import android.view.Display
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.runtime.MutableState
import androidx.compose.ui.test.*
import com.droiddeck.launcher.R
import com.droiddeck.launcher.SessionActivity
import com.droiddeck.launcher.input.InputControl
import com.droiddeck.launcher.input.InputLibraries
import com.droiddeck.launcher.input.InputRole
import com.droiddeck.launcher.input.InputSurfaceElement
import com.droiddeck.launcher.input.InputSurfaceStyle
import com.droiddeck.launcher.input.SecondScreenMode
import com.droiddeck.launcher.input.secondScreenModes
import com.droiddeck.launcher.session.SessionService
import com.droiddeck.launcher.session.SessionState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w800dp-h600dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SessionSecondScreenTest {
    @get:Rule val compose = createRobolectricComposeRule()
    private val context get() = RuntimeEnvironment.getApplication()
    private var previousMode = ""
    private var previousDeckPad = false

    @Before fun setUp() {
        previousMode = SessionState.mode
        previousDeckPad = SessionState.deckPad
        SessionState.deckPad = false
    }

    @After fun tearDown() {
        SessionState.mode = previousMode
        SessionState.deckPad = previousDeckPad
    }

    @Test fun pickerAlwaysOffersTheTrackpadTerminalAndControls() {
        assertEquals(
            listOf(SecondScreenMode.KEYBOARD_TRACKPAD, SecondScreenMode.TERMINAL, SecondScreenMode.CUSTOM_CONTROLS),
            secondScreenModes(none = false, deckPad = false, dashboard = false, desktop = false, steam = false),
        )
        assertEquals(
            listOf(SecondScreenMode.KEYBOARD_TRACKPAD, SecondScreenMode.TERMINAL, SecondScreenMode.DECK_CONTROLS,
                SecondScreenMode.CUSTOM_CONTROLS),
            secondScreenModes(none = false, deckPad = true, dashboard = false, desktop = false, steam = false),
        )
        assertEquals(
            listOf(SecondScreenMode.KEYBOARD_TRACKPAD, SecondScreenMode.TERMINAL, SecondScreenMode.CUSTOM_CONTROLS,
                SecondScreenMode.DESKTOP),
            secondScreenModes(none = false, deckPad = false, dashboard = false, desktop = true, steam = false),
        )
    }

    @Test fun pickerAddsTheDashboardPagesOnlyWhenThereArePagesAndSteamKeepsItsOwn() {
        val dashboard = secondScreenModes(none = false, deckPad = false, dashboard = true, desktop = false, steam = true)
        assertEquals(
            listOf(SecondScreenMode.KEYBOARD_TRACKPAD, SecondScreenMode.TERMINAL, SecondScreenMode.CUSTOM_CONTROLS,
                SecondScreenMode.DASHBOARD, SecondScreenMode.STEAM_QAM, SecondScreenMode.ART,
                SecondScreenMode.GUIDES, SecondScreenMode.MIRROR),
            dashboard,
        )
        assertEquals(
            listOf(SecondScreenMode.KEYBOARD_TRACKPAD, SecondScreenMode.TERMINAL, SecondScreenMode.CUSTOM_CONTROLS,
                SecondScreenMode.DASHBOARD, SecondScreenMode.GUIDES, SecondScreenMode.MIRROR),
            secondScreenModes(none = false, deckPad = false, dashboard = true, desktop = false, steam = false),
        )
        assertEquals(
            listOf(SecondScreenMode.NONE, SecondScreenMode.KEYBOARD_TRACKPAD, SecondScreenMode.TERMINAL,
                SecondScreenMode.CUSTOM_CONTROLS),
            secondScreenModes(none = true, deckPad = false, dashboard = false, desktop = false, steam = false),
        )
    }

    @Test fun rememberedPanelFallsBackToNothingWhenItIsNoLongerAvailable() {
        assertEquals(SecondScreenMode.TERMINAL,
            SecondScreenMode.opening("terminal", deckPad = false, steam = false))
        assertEquals(SecondScreenMode.NONE,
            SecondScreenMode.opening("deck-controls", deckPad = false, steam = false))
        assertEquals(SecondScreenMode.DECK_CONTROLS,
            SecondScreenMode.opening("deck-controls", deckPad = true, steam = false))
        assertEquals(SecondScreenMode.NONE,
            SecondScreenMode.opening("desktop", deckPad = true, bottomDesktop = false, steam = false))
        assertEquals(SecondScreenMode.DESKTOP,
            SecondScreenMode.opening("desktop", deckPad = true, bottomDesktop = true, steam = false))
        assertEquals(SecondScreenMode.NONE,
            SecondScreenMode.opening("steam-qam", deckPad = false, dashboard = true, steam = false))
        assertEquals(SecondScreenMode.STEAM_QAM,
            SecondScreenMode.opening("steam-qam", deckPad = false, dashboard = true, steam = true))
        assertEquals(SecondScreenMode.NONE,
            SecondScreenMode.opening(null, deckPad = true, steam = true))
    }

    @Test fun screenPickerChipShowsTheCurrentPanelAndReportsThePickedOne() {
        val picked = mutableListOf<SecondScreenMode>()
        val picker = ScreenPicker(
            modes = listOf(SecondScreenMode.KEYBOARD_TRACKPAD, SecondScreenMode.TERMINAL),
            current = SecondScreenMode.KEYBOARD_TRACKPAD,
            onPick = { picked += it },
        )
        compose.setContent {
            DroidDeckTheme {
                BottomScreenBar(BottomBarModel(title = null, onClose = null, onMenu = null,
                    onSteam = null, onQam = null, picker = picker))
            }
        }
        compose.onNodeWithContentDescription(context.getString(R.string.screen_picker_description,
            context.getString(SecondScreenMode.KEYBOARD_TRACKPAD.label))).performClick()
        compose.onNodeWithTag("screen-picker-menu").assertDoesNotExist()
        compose.onNodeWithTag("bottom-bar-menu").assertDoesNotExist()
        compose.onNodeWithTag("screen-picker:${SecondScreenMode.TERMINAL.id}").assertExists().performClick()
        assertEquals(listOf(SecondScreenMode.TERMINAL), picked)
    }

    @Test fun barWithoutAPickerShowsNoScreenChip() {
        compose.setContent {
            DroidDeckTheme {
                BottomScreenBar(BottomBarModel(title = "Session", onClose = null, onMenu = null,
                    onSteam = null, onQam = null))
            }
        }
        compose.onNodeWithTag("bottom-bar-screen").assertDoesNotExist()
    }

    @Test fun provisionalBottomScreenPanelSettlesOnlyOnceTheSessionIsInFront() {
        val previousMode = SessionState.secondScreenMode
        val previousProvisional = SessionState.secondScreenProvisional
        SessionState.secondScreenMode = SecondScreenMode.NONE
        try {
            val activity = Robolectric.buildActivity(SessionActivity::class.java).get()
            val pip: MutableState<Boolean> = ReflectionHelpers.getField(activity, "pipUi\$delegate")
            fun settle() = ReflectionHelpers.callInstanceMethod<Unit>(activity, "settleDualScreenControls")
            SessionState.secondScreenProvisional = true
            ReflectionHelpers.setField(activity, "started", true)
            pip.value = true
            settle()
            assertTrue(SessionState.secondScreenProvisional)
            pip.value = false
            ReflectionHelpers.setField(activity, "started", false)
            settle()
            assertTrue(SessionState.secondScreenProvisional)
            ReflectionHelpers.setField(activity, "started", true)
            settle()
            assertFalse(SessionState.secondScreenProvisional)
        } finally {
            SessionState.secondScreenMode = previousMode
            SessionState.secondScreenProvisional = previousProvisional
        }
    }

    @Test fun terminalOpenedBeforeItWasReadyIsRetriedButOtherPanelsAreLeftAlone() {
        SessionState.mode = SessionService.MODE_STEAM
        val activity = Robolectric.buildActivity(SessionActivity::class.java).get()
        val display = activity.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val panel = SecondScreenPresentation(activity, display, {}, {}, {})
        try {
            panel.show()
            panel.showMode(SecondScreenMode.KEYBOARD_TRACKPAD)
            val root = panel.window!!.decorView
            val trackpad = descendants(root).toList()
            panel.retryTerminal()
            assertEquals(trackpad, descendants(root).toList())
            panel.showMode(SecondScreenMode.TERMINAL)
            val notReady = context.getString(R.string.second_terminal_not_ready)
            val before = descendants(root).filter { (it as? TextView)?.text == notReady }.single()
            panel.retryTerminal()
            val after = descendants(root).filter { (it as? TextView)?.text == notReady }.single()
            assertTrue(before !== after)
        } finally {
            panel.closeControls()
        }
    }

    @Test fun profileRefreshLeavesTerminalAndDashboardIntact() {
        val activity = Robolectric.buildActivity(SessionActivity::class.java).get()
        val display = activity.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val panel = SecondScreenPresentation(activity, display, {}, {}, {}, dashboard = { androidx.compose.material3.Text("Dashboard") })
        try {
            panel.show()
            for (mode in listOf(SecondScreenMode.TERMINAL, SecondScreenMode.DASHBOARD)) {
                panel.showMode(mode)
                val root = panel.window!!.decorView
                val before = descendants(root).toList()
                val terminal: Any? = ReflectionHelpers.getField(panel, "terminalPanel")
                panel.refreshControls()
                assertEquals(before, descendants(root).toList())
                assertSame(terminal, ReflectionHelpers.getField<Any?>(panel, "terminalPanel"))
            }
        } finally { panel.closeControls() }
    }

    @Test fun profileRefreshUpdatesControlsWithoutClosingTheFieldKeyboard() {
        SessionState.mode = SessionService.MODE_STEAM
        val activity = Robolectric.buildActivity(SessionActivity::class.java).get()
        val display = activity.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        var closed = 0
        val panel = SecondScreenPresentation(activity, display, {}, {}, {}, onKeyboardClosed = { closed++ })
        try {
            panel.show()
            panel.showMode(SecondScreenMode.CUSTOM_CONTROLS)
            panel.requestKeyboard(forField = true)
            val host: Any = ReflectionHelpers.getField(panel, "keyboardHost")
            val shown: MutableState<Boolean> = ReflectionHelpers.getField(panel, "keyboardShown")
            shown.value = true
            ReflectionHelpers.setField(panel, "imeSeen", true)
            val controls = descendants(panel.window!!.decorView).filterIsInstance<InputSurfaceView>().single()
            val element = InputSurfaceElement(InputControl.A, .3f, .2f, .2f, .2f, "updated")
            InputLibraries.update(activity) { library ->
                val layout = library.activeLayout(false, InputRole.SECONDARY)!!
                library.withLayout(layout.copy(elements = listOf(element), style = InputSurfaceStyle(opacity = 35)))
            }
            panel.refreshControls()
            assertSame(controls, descendants(panel.window!!.decorView).filterIsInstance<InputSurfaceView>().single())
            val child = descendants(controls).single { it.tag == element }
            assertEquals(.35f, child.alpha, .001f)
            assertSame(host, ReflectionHelpers.getField<Any>(panel, "keyboardHost"))
            assertTrue(panel.fieldKeyboardOpen)
            assertTrue(shown.value)
            assertTrue(ReflectionHelpers.getField<Boolean>(panel, "imeSeen"))
            assertEquals(0, closed)
        } finally { panel.closeControls() }
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
    }
}
