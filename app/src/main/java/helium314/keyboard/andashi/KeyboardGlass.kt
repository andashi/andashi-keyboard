// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.andashi

import android.app.Dialog
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.annotation.RequiresApi
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.ResourceUtils
import java.util.function.Consumer
import kotlin.math.roundToInt

/**
 * The IME itself fills the screen so key popups can extend above the keyboard.
 * An attached window behind it limits cross-window blur to the docked keybed.
 */
class KeyboardGlass(
    private val ime: InputMethodService,
    private val reloadKeyboard: Consumer<Boolean>,
) {
    private val manager = ime.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val resolver = ime.contentResolver
    private val uri = KeyboardLookStore.configUri(ime)
    private val settingsUri = KeyboardSettingsConfig.configUri(ime)
    private val update = Runnable { render() }
    private var frame: View? = null
    private var panel: Dialog? = null
    private var visible = false
    private var docked = false
    private var color: Int? = null
    private var panelHeight = 0
    private var panelColor: Int? = null
    private var panelBlur = 0
    private val blurListener = Consumer<Boolean> { requestRender() }
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, changedUri: android.net.Uri?) {
            reloadKeyboard.accept(changedUri == settingsUri)
            requestRender()
        }
    }

    fun start() {
        resolver.registerContentObserver(uri, false, observer)
        resolver.registerContentObserver(settingsUri, false, observer)
    }

    fun stop() {
        resolver.unregisterContentObserver(observer)
        hide()
    }

    fun attach(inputView: View) {
        frame = inputView.findViewById(R.id.main_keyboard_frame)
        color = null
        requestRender()
    }

    fun show() {
        if (!visible && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.addCrossWindowBlurEnabledListener({ handler.post(it) }, blurListener)
        }
        visible = true
        requestRender()
    }

    fun hide() {
        if (visible && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.removeCrossWindowBlurEnabledListener(blurListener)
        }
        visible = false
        handler.removeCallbacks(update)
        dismissPanel()
    }

    fun onInsets(isDocked: Boolean) {
        docked = isDocked
        requestRender()
    }

    private fun requestRender() {
        handler.removeCallbacks(update)
        handler.post(update)
    }

    private fun render() {
        val frame = frame ?: return
        val look = KeyboardLookStore.forUser(ime).read().look
        val dark = look.usesDarkSurface(ResourceUtils.isNight(frame.resources))
        val parent = ime.window?.window
        val paintedBehind = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            visible && docked && frame.isShown && frame.height > 0 && look.blurDp > 0f &&
            manager.isCrossWindowBlurEnabled && parent?.decorView?.windowToken != null
        ) {
            val radius = (look.blurDp * frame.resources.displayMetrics.density).roundToInt()
            showPanel(parent.decorView, frame.height, radius, look.keybedColor(dark, translucent = true))
        } else {
            dismissPanel()
            false
        }
        val background = if (paintedBehind) Color.TRANSPARENT else look.keybedColor(dark, translucent = false)
        if (color != background || (frame.background as? ColorDrawable)?.color != background) {
            frame.setBackgroundColor(background)
            color = background
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun showPanel(parent: View, height: Int, radius: Int, tint: Int): Boolean {
        val dialog = panel ?: Dialog(ime, R.style.AndashiKeyboardBlurPanel).also { created ->
            val window = requireNotNull(created.window)
            window.setType(WindowManager.LayoutParams.TYPE_APPLICATION_MEDIA)
            window.attributes = window.attributes.apply {
                token = parent.windowToken
                format = PixelFormat.TRANSLUCENT
                setFitInsetsTypes(0)
                flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            created.setContentView(View(ime))
            try {
                created.show()
            } catch (_: WindowManager.BadTokenException) {
                return false
            }
            window.setGravity(Gravity.BOTTOM)
            panel = created
        }
        val window = requireNotNull(dialog.window)
        if (height != panelHeight) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, height)
            panelHeight = height
        }
        if (tint != panelColor) {
            window.setBackgroundDrawable(ColorDrawable(tint))
            panelColor = tint
        }
        if (radius != panelBlur) {
            window.setBackgroundBlurRadius(radius)
            panelBlur = radius
        }
        return true
    }

    private fun dismissPanel() {
        panel?.dismiss()
        panel = null
        panelHeight = 0
        panelColor = null
        panelBlur = 0
    }
}
