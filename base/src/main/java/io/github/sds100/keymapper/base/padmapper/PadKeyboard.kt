package io.github.sds100.keymapper.base.padmapper

import android.content.ComponentName
import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import timber.log.Timber

/**
 * Controller-Tastatur als normale Android-Tastatur, benutzbar in jeder App.
 * Tasten und Sticks kommen über die Bedienungshilfe (auch wenn sonst der Mapper zuhört) oder direkt vom System.
 */
class PadKeyboard : InputMethodService() {
    companion object {
        /** Gerade sichtbar */
        var shown: PadKeyboard? = null
            private set

        private const val CLASS = "io.github.sds100.keymapper.base.padmapper.PadKeyboard"

        fun id(ctx: Context): String = ComponentName(ctx.packageName, CLASS).flattenToShortString()

        fun enabled(ctx: Context): Boolean = try {
            ctx.getSystemService(InputMethodManager::class.java).enabledInputMethodList.any { it.id == id(ctx) }
        } catch (_: Exception) {
            false
        }

        private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("padkeyboard", Context.MODE_PRIVATE)

        /** Mit Controller automatisch diese Tastatur nehmen, ohne wieder die normale */
        fun auto(ctx: Context) = prefs(ctx).getBoolean("auto", true)
        fun setAuto(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("auto", on).apply()

        fun normal(ctx: Context): String? = prefs(ctx).getString("normal", null)
            ?: ctx.getSystemService(InputMethodManager::class.java)
                ?.enabledInputMethodList?.firstOrNull { it.packageName != ctx.packageName }?.id

        fun setNormal(ctx: Context, id: String) = prefs(ctx).edit().putString("normal", id).apply()

        /** Mit 🌐 bewusst weggeschaltet: bis zum nächsten Anstecken nicht wieder umschalten */
        var dismissed = false
    }

    private var view: PadKeysView? = null

    private val target = object : TypeTarget {
        private val ic get() = currentInputConnection
        private val raw get() = (currentInputEditorInfo?.inputType ?: 0) == InputType.TYPE_NULL

        override fun insert(text: String) {
            ic?.commitText(text, 1)
        }

        override fun backspace() {
            val c = ic ?: return
            if (raw) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            } else if (!c.getSelectedText(0).isNullOrEmpty()) {
                c.commitText("", 1)
            } else {
                c.deleteSurroundingTextInCodePoints(1, 0)
            }
        }

        override fun moveCursor(d: Int) = sendDownUpKeyEvents(if (d < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)

        override fun enter() {
            val o = currentInputEditorInfo?.imeOptions ?: 0
            val action = o and EditorInfo.IME_MASK_ACTION
            if (o and EditorInfo.IME_FLAG_NO_ENTER_ACTION == 0 && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic?.performEditorAction(action)
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
        }

        override fun close() = requestHideSelf(0)

        override fun before(): String = try {
            ic?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        } catch (_: Exception) {
            ""
        }

        override fun replace(n: Int, text: String) {
            val c = ic ?: return
            c.beginBatchEdit()
            c.deleteSurroundingText(n, 0)
            c.commitText(text, 1)
            c.endBatchEdit()
        }

        override val secret: Boolean
            get() {
                val t = currentInputEditorInfo?.inputType ?: return false
                val v = t and InputType.TYPE_MASK_VARIATION
                return when (t and InputType.TYPE_MASK_CLASS) {
                    InputType.TYPE_CLASS_TEXT -> v == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                        v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                    InputType.TYPE_CLASS_NUMBER -> v == InputType.TYPE_NUMBER_VARIATION_PASSWORD
                    else -> false
                }
            }

        override val enterLabel get() = tr("Senden", "Enter")

        override val switchKeyboard: (() -> Unit) = {
            dismissed = true
            val id = normal(this@PadKeyboard)
            try {
                if (id != null) switchInputMethod(id) else getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            } catch (_: Exception) {
                getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Lang.init(this)
        PadStyle.refresh(this)
        Haptics.init(this)
    }

    override fun onCreateInputView(): View {
        val v = PadKeysView(this, target)
        view = v
        return FrameLayout(this).apply {
            addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
            setOnApplyWindowInsetsListener { me, i ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val b = i.getInsets(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
                    me.setPadding(b.left, 0, b.right, b.bottom)
                }
                i
            }
        }
    }

    // Ein Controller zählt für Android oft als "echte Tastatur" – trotzdem immer anzeigen
    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return true
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        Lang.init(this)
        // Sprache oder Feldart kann sich geändert haben
        if (!restarting) setInputView(onCreateInputView())
        view?.setShift((currentInputConnection?.getCursorCapsMode(info?.inputType ?: 0) ?: 0) != 0)
        view?.refresh()
        update(this)
    }

    override fun onUpdateSelection(a: Int, b: Int, c: Int, d: Int, e: Int, f: Int) {
        super.onUpdateSelection(a, b, c, d, e, f)
        view?.refresh()
    }

    override fun onFinishInputView(finishing: Boolean) {
        super.onFinishInputView(finishing)
        update(null)
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        update(null)
    }

    override fun onDestroy() {
        if (shown === this) update(null)
        super.onDestroy()
    }

    private fun update(k: PadKeyboard?) {
        if (shown === k) return
        shown = k
        GamepadMode.instance?.keyboardChanged()
    }

    // ---- Eingaben: von der Bedienungshilfe oder direkt ----

    fun onPad(e: KeyEvent): Boolean {
        val v = view ?: return false
        if (e.action == KeyEvent.ACTION_DOWN) return v.onPad(e.keyCode, e.repeatCount)
        return true
    }

    fun onStick(e: MotionEvent): Boolean = view?.onStick(e) == true

    private fun pad(e: KeyEvent) = isInputViewShown && Keys.isGamepad(e) && e.keyCode != KeyEvent.KEYCODE_BUTTON_MODE

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        if (pad(event)) onPad(event) else super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (pad(event)) true else super.onKeyUp(keyCode, event)

    override fun onGenericMotionEvent(event: MotionEvent): Boolean =
        if (isInputViewShown && onStick(event)) true else super.onGenericMotionEvent(event)
}

/** Umschalten zwischen Controller-Tastatur und normaler Tastatur – das darf nur die Bedienungshilfe (ab Android 11) */
object KeyboardSwitch {
    fun padConnected(): Boolean = InputDevice.getDeviceIds().any { id ->
        val d = InputDevice.getDevice(id)
        d != null && !d.isVirtual && d.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
    }

    fun apply(svc: android.accessibilityservice.AccessibilityService) {
        if (Build.VERSION.SDK_INT < 34) return
        try {
            val cur = android.provider.Settings.Secure.getString(svc.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)
            val ours = PadKeyboard.id(svc)
            val want = padConnected() && PadKeyboard.auto(svc) && !PadKeyboard.dismissed && PadKeyboard.enabled(svc)
            if (want && cur != ours) {
                if (cur != null) PadKeyboard.setNormal(svc, cur)
                svc.softKeyboardController.switchToInputMethod(ours)
            } else if (!want && cur == ours) {
                PadKeyboard.normal(svc)?.let { svc.softKeyboardController.switchToInputMethod(it) }
            }
        } catch (e: Exception) {
            Timber.e(e, "PadDeck: Tastatur umschalten")
        }
    }
}
