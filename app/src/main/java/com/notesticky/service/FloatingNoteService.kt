package com.notesticky.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.notesticky.MainActivity
import com.notesticky.R
import com.notesticky.data.Note
import com.notesticky.data.NoteDatabase
import com.notesticky.ui.theme.NoteColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.max

class FloatingNoteService : Service() {

    private lateinit var windowManager: WindowManager
    private var floatingView: View? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var params: WindowManager.LayoutParams? = null
    private var isExpanded = false
    private var currentColorIndex = 0
    private var isEditing = false

    companion object {
        const val CHANNEL_ID = "note_sticky_floating"
        const val ACTION_START = "action_start"
        const val ACTION_STOP = "action_stop"
        const val ACTION_TOGGLE = "action_toggle"

        private var isRunning = false
        private const val MIN_SIZE = 220
        private const val CORNER_RADIUS_DP = 16f

        fun isServiceRunning(): Boolean = isRunning

        fun start(context: Context) {
            val intent = Intent(context, FloatingNoteService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingNoteService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                toggleExpand()
                return START_STICKY
            }
        }

        startForeground(1, buildNotification())
        isRunning = true
        showFloatingView()
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleIntent = Intent(this, FloatingNoteService::class.java).apply {
            action = ACTION_TOGGLE
        }
        val togglePi = PendingIntent.getService(
            this, 1, toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("便签悬浮窗运行中")
            .setContentText("点击回到主界面")
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentIntent(pi)
            .addAction(0, if (isExpanded) "收起" else "展开", togglePi)
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "便签悬浮窗",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "便签悬浮窗服务通知"
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun makeRoundedBackground(color: Int): GradientDrawable {
        val density = resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = CORNER_RADIUS_DP * density
            setStroke(1, android.graphics.Color.parseColor("#22000000"))
        }
    }

    private fun setContainerColor(colorIndex: Int) {
        currentColorIndex = colorIndex
        val container = floatingView?.findViewById<FrameLayout>(R.id.note_container) ?: return
        val color = NoteColors.getOrElse(colorIndex) { NoteColors[0] }.toArgb()
        container.background = makeRoundedBackground(color)
    }

    private fun setWindowFocusable(focusable: Boolean) {
        val p = params ?: return
        if (focusable) {
            p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        windowManager.updateViewLayout(floatingView, p)
        isEditing = focusable
    }

    @SuppressLint("InflateParams")
    private fun showFloatingView() {
        if (floatingView != null) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_note, null)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            450, 300,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100
            y = 200
        }

        floatingView?.let { view ->
            setupDrag(view)
            setupResize(view)
            setupCollapseExpand(view)
            setupContentSave(view)
            setupColors(view)
            setupEditInteractions(view)
        }

        windowManager.addView(floatingView, params)
        loadPinnedNote()
    }

    private fun toggleExpand() {
        if (floatingView == null) return
        isExpanded = !isExpanded
        applyExpandedState()
    }

    private fun applyExpandedState() {
        val view = floatingView ?: return
        val editText = view.findViewById<EditText>(R.id.note_content)
        val colorBar = view.findViewById<View>(R.id.color_bar)
        val resizeHandle = view.findViewById<ImageView>(R.id.resize_handle)
        val expandBtn = view.findViewById<ImageView>(R.id.btn_expand)

        if (isExpanded) {
            editText.visibility = View.VISIBLE
            colorBar.visibility = View.VISIBLE
            resizeHandle.visibility = View.VISIBLE
        } else {
            editText.visibility = View.GONE
            colorBar.visibility = View.GONE
            resizeHandle.visibility = View.GONE
        }
        expandBtn.rotation = if (isExpanded) 180f else 0f
    }

    private fun setupEditInteractions(view: View) {
        val editText = view.findViewById<EditText>(R.id.note_content)
        val rootContainer = view.findViewById<FrameLayout>(R.id.note_container)

        editText.setOnClickListener {
            if (!isEditing) {
                setWindowFocusable(true)
                editText.requestFocus()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
            }
        }

        rootContainer.setOnTouchListener { _, event ->
            if (isEditing && event.action == MotionEvent.ACTION_DOWN) {
                val loc = IntArray(2)
                editText.getLocationOnScreen(loc)
                val ex = loc[0]
                val ey = loc[1]
                val ew = editText.width
                val eh = editText.height
                val inEditArea = event.rawX >= ex && event.rawX <= ex + ew &&
                        event.rawY >= ey && event.rawY <= ey + eh
                if (!inEditArea) {
                    editText.clearFocus()
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.hideSoftInputFromWindow(editText.windowToken, 0)
                    saveCurrentContent(editText.text.toString())
                    updatePreview(view.findViewById(R.id.note_preview), editText.text.toString())
                    setWindowFocusable(false)
                }
            }
            false
        }

        editText.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && isEditing) {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(editText.windowToken, 0)
                saveCurrentContent(editText.text.toString())
                updatePreview(view.findViewById(R.id.note_preview), editText.text.toString())
                setWindowFocusable(false)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDrag(view: View) {
        val header = view.findViewById<View>(R.id.drag_handle)
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        header.setOnTouchListener { _, event ->
            if (isEditing) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params!!.x
                    initialY = params!!.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    return@setOnTouchListener true
                }
                MotionEvent.ACTION_MOVE -> {
                    params!!.x = initialX + (event.rawX - initialTouchX).toInt()
                    params!!.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(floatingView, params)
                    return@setOnTouchListener true
                }
            }
            false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupResize(view: View) {
        val resizeHandle = view.findViewById<ImageView>(R.id.resize_handle)
        var startWidth = 0
        var startHeight = 0
        var startTouchX = 0f
        var startTouchY = 0f

        resizeHandle.setOnTouchListener { _, event ->
            if (isEditing) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startWidth = params!!.width
                    startHeight = params!!.height
                    startTouchX = event.rawX
                    startTouchY = event.rawY
                    return@setOnTouchListener true
                }
                MotionEvent.ACTION_MOVE -> {
                    val newWidth = max(MIN_SIZE, startWidth + (event.rawX - startTouchX).toInt())
                    val newHeight = max(MIN_SIZE, startHeight + (event.rawY - startTouchY).toInt())
                    params!!.width = newWidth
                    params!!.height = newHeight
                    windowManager.updateViewLayout(floatingView, params)
                    return@setOnTouchListener true
                }
            }
            false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupCollapseExpand(view: View) {
        val expandBtn = view.findViewById<ImageView>(R.id.btn_expand)
        val header = view.findViewById<View>(R.id.drag_handle)

        var lastClickTime = 0L
        header.setOnClickListener {
            if (isEditing) return@setOnClickListener
            val now = System.currentTimeMillis()
            if (now - lastClickTime < 300) {
                toggleExpand()
            }
            lastClickTime = now
        }
        expandBtn.setOnClickListener {
            if (isEditing) return@setOnClickListener
            toggleExpand()
        }

        val closeBtn = view.findViewById<ImageView>(R.id.btn_close)
        closeBtn.setOnClickListener { stopSelf() }
    }

    private fun setupContentSave(view: View) {
    }

    private fun setupColors(view: View) {
        val colorBar = view.findViewById<LinearLayout>(R.id.color_bar)

        NoteColors.take(6).forEachIndexed { index, color ->
            val colorInt = color.toArgb()
            val dot = View(this).apply {
                background = makeRoundedBackground(colorInt)
                layoutParams = LinearLayout.LayoutParams(
                    (32 * resources.displayMetrics.density).toInt(),
                    (32 * resources.displayMetrics.density).toInt()
                ).apply {
                    leftMargin = if (index == 0) (12 * resources.displayMetrics.density).toInt()
                        else (8 * resources.displayMetrics.density).toInt()
                    topMargin = (6 * resources.displayMetrics.density).toInt()
                    bottomMargin = (6 * resources.displayMetrics.density).toInt()
                }
                setOnClickListener {
                    setContainerColor(index)
                    saveColor(index)
                }
            }
            colorBar.addView(dot)
        }
    }

    private fun updatePreview(tv: TextView, content: String) {
        val preview = if (content.length > 40) content.substring(0, 40) + "..." else content
        tv.text = preview.ifEmpty { "点击添加便签..." }
    }

    private fun loadPinnedNote() {
        scope.launch {
            val noteDao = NoteDatabase.getInstance(this@FloatingNoteService).noteDao()
            val note = noteDao.getPinned()
            val view = floatingView ?: return@launch

            val editText = view.findViewById<EditText>(R.id.note_content)
            val tvPreview = view.findViewById<TextView>(R.id.note_preview)

            if (note != null) {
                editText.setText(note.content)
                updatePreview(tvPreview, note.content)
                setContainerColor(note.colorIndex)
            } else {
                setContainerColor(0)
            }
        }
    }

    private fun saveCurrentContent(content: String) {
        if (content.isBlank()) return
        scope.launch {
            val dao = NoteDatabase.getInstance(this@FloatingNoteService).noteDao()
            val pinned = dao.getPinned()
            if (pinned != null) {
                dao.update(pinned.copy(content = content, updatedAt = System.currentTimeMillis()))
            } else {
                dao.insert(Note(content = content, isPinned = true, colorIndex = currentColorIndex))
            }
        }
    }

    private fun saveColor(colorIndex: Int) {
        scope.launch {
            val dao = NoteDatabase.getInstance(this@FloatingNoteService).noteDao()
            val pinned = dao.getPinned()
            if (pinned != null) {
                dao.update(pinned.copy(colorIndex = colorIndex, updatedAt = System.currentTimeMillis()))
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        floatingView?.let { windowManager.removeView(it) }
        floatingView = null
        scope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}