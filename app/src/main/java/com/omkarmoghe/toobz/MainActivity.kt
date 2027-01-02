package com.omkarmoghe.toobz

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.mozilla.geckoview.GeckoView

class MainActivity : Activity() {
    private lateinit var browser: GeckoView
    private lateinit var controls: LinearLayout
    private lateinit var status: TextView
    private lateinit var searchInput: EditText
    private lateinit var pointerButton: Button
    private lateinit var remotePointer: RemotePointerView
    private var remotePointerEnabled = false
    private var browserController: BrowserController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(12), dp(4), dp(12), dp(8))
            text = "Starting GeckoView…"
        }
        browser = GeckoView(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
        }
        remotePointer = RemotePointerView(this)

        pointerButton = Button(this).apply {
            text = "Pointer: off"
            setOnClickListener { setRemotePointerEnabled(!remotePointerEnabled) }
        }
        searchInput = EditText(this).apply {
            hint = "Search YouTube"
            setHighlightColor(resources.getColor(R.color.search_selection, theme))
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setSingleLine(true)
            setPadding(dp(12), 0, dp(12), 0)
            setOnEditorActionListener { _, actionId, event ->
                val enterPressed = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                    event.action == KeyEvent.ACTION_DOWN
                if (actionId == EditorInfo.IME_ACTION_SEARCH || enterPressed) {
                    submitYouTubeSearch()
                    true
                } else {
                    false
                }
            }
        }
        val searchButton = Button(this).apply {
            text = "Search"
            setOnClickListener { submitYouTubeSearch() }
        }
        controls.addView(pointerButton)
        controls.addView(
            searchInput,
            LinearLayout.LayoutParams(0, dp(52), 1f).apply {
                leftMargin = dp(8)
                rightMargin = dp(4)
            },
        )
        controls.addView(searchButton)
        root.addView(controls)
        root.addView(status)
        val browserContainer = FrameLayout(this)
        browserContainer.addView(
            browser,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        browserContainer.addView(
            remotePointer,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        root.addView(
            browserContainer,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ),
        )
        setContentView(root)
        remotePointer.setCursorVisible(false)

        browserController = BrowserController(
            context = applicationContext,
            view = browser,
            onStatusChanged = { status.text = it },
            onFullScreenChanged = ::setBrowserFullScreen,
        )
        browserController?.start()
        focusYouTubeSearch()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_SEARCH && event.repeatCount == 0 &&
            controls.visibility == View.VISIBLE
        ) {
            setRemotePointerEnabled(false)
            focusYouTubeSearch()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_MENU && event.action == KeyEvent.ACTION_DOWN &&
            event.repeatCount == 0
        ) {
            setRemotePointerEnabled(!remotePointerEnabled)
            return true
        }

        if (remotePointerEnabled && isRemotePointerKey(event.keyCode)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (remotePointer.moveBy(0f, -pointerStep())) {
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (remotePointer.moveBy(0f, pointerStep())) {
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (remotePointer.moveBy(-pointerStep(), 0f)) {
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (remotePointer.moveBy(pointerStep(), 0f)) {
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    -> {
                        if (event.repeatCount == 0) tapAtRemotePointer()
                        return true
                    }
                    KeyEvent.KEYCODE_SEARCH,
                    -> {
                        setRemotePointerEnabled(false)
                        if (event.keyCode == KeyEvent.KEYCODE_SEARCH) focusYouTubeSearch()
                        return true
                    }
                }
            }

            // Keep pointer key-up events from reaching the web page.
            if (event.action == KeyEvent.ACTION_UP) return true
        }

        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        browserController?.onResume()
    }

    override fun onPause() {
        browserController?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        browserController?.close()
        browserController = null
        super.onDestroy()
    }

    private fun setBrowserFullScreen(fullScreen: Boolean) {
        controls.visibility = if (fullScreen) View.GONE else View.VISIBLE
        status.visibility = if (fullScreen) View.GONE else View.VISIBLE
        WindowCompat.setDecorFitsSystemWindows(window, !fullScreen)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            if (fullScreen) {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            } else {
                show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    private fun focusYouTubeSearch() {
        searchInput.requestFocus()
        searchInput.post {
            val inputMethodManager =
                getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            inputMethodManager.showSoftInput(searchInput, 0)
        }
    }

    private fun submitYouTubeSearch() {
        val query = searchInput.text.toString().trim()
        if (query.isEmpty()) {
            focusYouTubeSearch()
            return
        }

        val inputMethodManager =
            getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        inputMethodManager.hideSoftInputFromWindow(searchInput.windowToken, 0)
        browserController?.searchYouTube(query)
        setRemotePointerEnabled(true)
    }

    private fun setRemotePointerEnabled(enabled: Boolean) {
        remotePointerEnabled = enabled
        remotePointer.setCursorVisible(enabled)
        pointerButton.text = if (enabled) "Pointer: on" else "Pointer: off"
        pointerButton.isSelected = enabled
        if (enabled) browser.requestFocus()
    }

    private fun pointerStep(): Float = dp(48).toFloat()

    private fun isRemotePointerKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_UP ||
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_SEARCH

    private fun tapAtRemotePointer() {
        val now = android.os.SystemClock.uptimeMillis()
        val x = remotePointer.cursorX
        val y = remotePointer.cursorY
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        browser.dispatchTouchEvent(down)

        val upTime = android.os.SystemClock.uptimeMillis().coerceAtLeast(now)
        val up = MotionEvent.obtain(
            now,
            upTime,
            MotionEvent.ACTION_UP,
            x,
            y,
            0,
        ).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        browser.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private class RemotePointerView(context: Context) : View(context) {
        private val blackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = dp(5).toFloat()
        }
        private val bluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = context.getColor(R.color.pastel_blue)
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
        }
        private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        var cursorX = 0f
            private set
        var cursorY = 0f
            private set
        private var cursorVisible = false
        private var hasPosition = false

        override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
            super.onSizeChanged(width, height, oldWidth, oldHeight)
            if (!hasPosition && width > 0 && height > 0) {
                cursorX = width / 2f
                cursorY = height / 2f
                hasPosition = true
            } else {
                cursorX = cursorX.coerceIn(0f, width.toFloat())
                cursorY = cursorY.coerceIn(0f, height.toFloat())
            }
        }

        fun setCursorVisible(visible: Boolean) {
            cursorVisible = visible
            if (visible && width > 0 && height > 0 && !hasPosition) {
                cursorX = width / 2f
                cursorY = height / 2f
                hasPosition = true
            }
            invalidate()
        }

        fun moveBy(dx: Float, dy: Float): Boolean {
            val newX = (cursorX + dx).coerceIn(0f, width.toFloat())
            val newY = (cursorY + dy).coerceIn(0f, height.toFloat())
            if (newX == cursorX && newY == cursorY) return false
            cursorX = newX
            cursorY = newY
            invalidate()
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (!cursorVisible) return
            val radius = dp(12).toFloat()
            canvas.drawCircle(cursorX, cursorY, radius, blackPaint)
            canvas.drawCircle(cursorX, cursorY, radius, bluePaint)
            canvas.drawCircle(cursorX, cursorY, dp(3).toFloat(), centerPaint)
        }

        private fun dp(value: Int): Int =
            (value * resources.displayMetrics.density).toInt()
    }
}
