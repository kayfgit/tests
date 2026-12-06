package io.github.kayfgit.blackboard

import android.animation.LayoutTransition
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.OrientationEventListener
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.cos
import kotlin.math.sin

/**
 * The whole app: a full-screen board, the toolbar at the bottom (hand, text, colors, undo), the
 * thickness picker above it when asked for, and buttons to go home and to hide or show the tools.
 */
class MainActivity : Activity() {
    lateinit var board: Board
        private set
    lateinit var boardView: BoardView
        private set
    lateinit var toolbar: ToolbarView
        private set
    lateinit var thicknessPicker: ThicknessView
        private set
    lateinit var homeButton: RoundButton
        private set
    lateinit var toggleButton: RoundButton
        private set
    lateinit var editor: TextEditor
        private set

    /** The first-launch tour, while it is on screen. */
    var welcome: WelcomeView? = null
        private set
    private var welcomeBack: Any? = null

    /** Clockwise rotation (0, 90, 180, 270) that keeps icons and new text upright for the person. */
    var iconTurn: Int = 0
        private set

    private val handler = Handler(Looper.getMainLooper())
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()
    private val readHandwriting = Runnable { readHandwriting() }
    private val saveSoon = Runnable { save() }
    private lateinit var store: BoardFile
    private var orientationListener: OrientationEventListener? = null

    @Volatile private var recognizer: Recognizer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = BoardFile(File(filesDir, BOARD_FILE))
        // Survive anything that recreates the activity without killing the app (e.g. resizing in
        // split screen); otherwise pick up where the person left off.
        board = lastNonConfigurationInstance as? Board ?: loadBoard()
        board.onChanged = {
            handler.removeCallbacks(saveSoon)
            handler.postDelayed(saveSoon, SAVE_AFTER_MS)
        }
        boardView = BoardView(this, board).apply { onBoardChanged = ::showToolState }
        toolbar = ToolbarView(
            this,
            Chalk.colors,
            onHand = { switchTool(Tool.PAN) },
            onText = { switchTool(Tool.TEXT) },
            onColor = ::pickColor,
            onUndo = ::undo,
        )
        thicknessPicker = ThicknessView(this) { thickness ->
            board.thickness = thickness
            showToolState()
        }.apply { visibility = View.GONE }
        homeButton =
            RoundButton(this, getDrawable(R.drawable.ic_home), description = getString(R.string.home), floating = true)
        homeButton.setOnClickListener {
            board.goHome()
            boardView.invalidate()
        }
        toggleButton = RoundButton(this, description = getString(R.string.hide_tools), floating = true)
        toggleButton.setOnClickListener {
            board.toolsVisible = !board.toolsVisible
            if (!board.toolsVisible) thicknessPicker.visibility = View.GONE
            showToolsVisibility()
        }

        val dp = resources.displayMetrics.density
        val gap = (GAP_DP * dp).toInt()
        val controls = ControlsLayout(this, canHelp = { !boardView.controller.isTouched }) {
            toolbar.buttons + homeButton + toggleButton + thicknessPicker
        }.apply {
            orientation = LinearLayout.VERTICAL
            // Things appearing, disappearing and making room slide and fade instead of jumping.
            layoutTransition = LayoutTransition().apply { enableTransitionType(LayoutTransition.CHANGING) }
            fun params(gravity: Int) = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                this.gravity = gravity
                bottomMargin = gap
            }
            addView(homeButton, params(Gravity.END).apply { marginEnd = gap })
            addView(toggleButton, params(Gravity.END).apply { marginEnd = gap })
            addView(thicknessPicker, params(Gravity.CENTER_HORIZONTAL))
            addView(
                toolbar,
                params(Gravity.CENTER_HORIZONTAL).apply {
                    bottomMargin = 0
                    marginStart = gap / 2
                    marginEnd = gap / 2
                },
            )
        }
        val root = FrameLayout(this)
        root.addView(
            boardView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        root.addView(
            controls,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            ),
        )
        editor = TextEditor(this, root, boardView, onDone = ::showToolState)
        setContentView(root)
        goFullScreen(root)
        if (!getSharedPreferences(PREFERENCES, MODE_PRIVATE).getBoolean(WELCOMED, false)) showWelcome(root, controls)
        boardView.setOnApplyWindowInsetsListener { view, insets ->
            val minimum = (BoardView.MIN_GESTURE_EDGE_DP * resources.displayMetrics.density).toInt()
            boardView.systemGestureBottom = maxOf(minimum, bottomGestureInset(insets))
            view.onApplyWindowInsets(insets)
        }
        // Keep the controls clear of the navigation bar and cutouts, even while the bars peek in.
        controls.setOnApplyWindowInsetsListener { view, insets ->
            val safe = safeInsets(insets)
            view.setPadding(safe[0], 0, safe[1], gap + safe[2])
            insets
        }

        boardView.interceptTouch = {
            // A touch on the board first closes whatever is open, without drawing.
            when {
                thicknessPicker.visibility == View.VISIBLE -> {
                    thicknessPicker.visibility = View.GONE
                    true
                }
                editor.isOpen -> {
                    editor.commit()
                    true
                }
                else -> false
            }
        }
        boardView.controller.onTextTap = { x, y ->
            val existing = editor.textAt(x, y)
            if (existing != null) editor.edit(existing) else editor.open(x, y, iconTurn)
        }
        boardView.controller.onHandwriting = {
            handler.removeCallbacks(readHandwriting)
            handler.postDelayed(readHandwriting, HANDWRITING_PAUSE_MS)
        }
        boardView.controller.onTouchStarted = { handler.removeCallbacks(readHandwriting) }
        // Any touch (writing more, moving the board) restarts the pause before reading.
        boardView.controller.onTouchEnded = {
            if (boardView.controller.pendingHandwriting.isNotEmpty()) {
                handler.removeCallbacks(readHandwriting)
                handler.postDelayed(readHandwriting, HANDWRITING_PAUSE_MS)
            }
        }
        orientationListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) = onDeviceOrientation(orientation)
        }
        worker.execute { loadRecognizer() }
        showToolState()
        showToolsVisibility()
    }

    override fun onResume() {
        super.onResume()
        orientationListener?.takeIf { it.canDetectOrientation() }?.enable()
    }

    override fun onPause() {
        orientationListener?.disable()
        editor.commit()
        save()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(readHandwriting)
        handler.removeCallbacks(saveSoon)
        worker.shutdown()
        super.onDestroy()
    }

    override fun onRetainNonConfigurationInstance(): Any = board

    private fun showWelcome(root: FrameLayout, controls: View) {
        board.toolsVisible = true
        showToolsVisibility()
        val steps = listOf(
            WelcomeStep(R.string.welcome_title_1, R.string.welcome_body_1, WelcomeArt.Kind.WELCOME),
            WelcomeStep(R.string.welcome_title_2, R.string.welcome_body_2, WelcomeArt.Kind.CHALK) {
                listOf(toolbar.swatches)
            },
            WelcomeStep(R.string.welcome_title_3, R.string.welcome_body_3, WelcomeArt.Kind.GESTURES),
            WelcomeStep(R.string.welcome_title_4, R.string.welcome_body_4, WelcomeArt.Kind.TEXT) {
                listOf(listOf(toolbar.hand, toolbar.text))
            },
            WelcomeStep(R.string.welcome_title_5, R.string.welcome_body_5, WelcomeArt.Kind.UNDO) {
                listOf(listOf(toolbar.undo), listOf(homeButton, toggleButton))
            },
        )
        // While the tour is up, screen readers stay in it too.
        val behind = listOf(boardView, controls)
        behind.forEach { it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        val view = WelcomeView(this, steps) {
            getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit().putBoolean(WELCOMED, true).apply()
            behind.forEach { it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO }
            welcome = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                (welcomeBack as? OnBackInvokedCallback)?.let(onBackInvokedDispatcher::unregisterOnBackInvokedCallback)
            }
            welcomeBack = null
        }
        root.addView(
            view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        welcome = view
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val callback = OnBackInvokedCallback { view.finish() }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            welcomeBack = callback
        }
    }

    /**
     * Before Android 13: Back closes the welcome first. (Android 13 and newer never call this; they
     * use the OnBackInvokedCallback registered in showWelcome, so the lint warning doesn't apply.)
     */
    @Deprecated("Android 13 and newer use OnBackInvokedCallback")
    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("GestureBackNavigation")
    override fun onBackPressed() {
        val open = welcome
        if (open != null) open.finish() else super.onBackPressed()
    }

    private fun loadBoard(): Board = try {
        store.load()?.let(Board::from) ?: Board()
    } catch (_: UnreadableBoardException) {
        // Keep the unreadable file for later rather than overwriting it, and start afresh.
        store.setAside()
        Board()
    }

    /** Saves the board now, off the main thread. Saves happen one at a time, in order. */
    fun save() {
        handler.removeCallbacks(saveSoon)
        val snapshot = board.snapshot(BoardStore.MAX_STEPS)
        saver.execute { runCatching { store.save(snapshot) } }
    }

    /** The phone turned (OrientationEventListener degrees): turn the icons, not the board. */
    fun onDeviceOrientation(orientation: Int) {
        val target = Turn.upright(orientation, displayRotation(), iconTurn)
        if (target == iconTurn) return
        iconTurn = target
        for (button in toolbar.buttons + homeButton + toggleButton) {
            button.animate().cancel()
            button.animate()
                .rotation(Turn.shortestTarget(button.rotation, target))
                .setDuration(TURN_MS)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun switchTool(tool: Tool) {
        thicknessPicker.visibility = View.GONE
        editor.commit()
        val next = if (board.tool == tool) Tool.DRAW else tool
        if (board.tool == Tool.TEXT && next != Tool.TEXT) readHandwriting()
        board.tool = next
        // Black text on the black board would be invisible: writing needs chalk, not the eraser.
        if (next == Tool.TEXT && board.color == Chalk.BLACK) board.color = Chalk.colors.first()
        showToolState()
    }

    private fun pickColor(color: Int) {
        if (color == board.color) {
            // Tapping the chalk already in hand opens (or closes) the thickness picker.
            thicknessPicker.visibility = if (thicknessPicker.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        } else {
            if (color == Chalk.BLACK) {
                // The eraser only erases: place what is being typed in its own color, read any
                // handwriting now, and put the text tool down so erasing is never read as writing.
                editor.commit()
                if (board.tool == Tool.TEXT) {
                    readHandwriting()
                    board.tool = Tool.DRAW
                }
            }
            board.color = color
            editor.setColor(color)
        }
        if (board.tool == Tool.PAN) board.tool = Tool.DRAW
        showToolState()
    }

    private fun undo() {
        thicknessPicker.visibility = View.GONE
        editor.commit()
        if (board.undo()) boardView.invalidate()
        showToolState()
    }

    private fun showToolState() {
        toolbar.show(board.tool, board.color, board.canUndo, board.thicknessFraction)
        thicknessPicker.thickness = board.thickness
        thicknessPicker.color = board.color
    }

    private fun showToolsVisibility() {
        val visible = board.toolsVisible
        toolbar.visibility = if (visible) View.VISIBLE else View.GONE
        homeButton.visibility = if (visible) View.VISIBLE else View.GONE
        toggleButton.icon = getDrawable(if (visible) R.drawable.ic_hide_tools else R.drawable.ic_show_tools)
        toggleButton.contentDescription = getString(if (visible) R.string.hide_tools else R.string.show_tools)
    }

    private fun loadRecognizer() {
        if (recognizer != null) return
        recognizer = runCatching { Recognizer(HandwritingNet(assets.open(MODEL).use { it.readBytes() })) }.getOrNull()
    }

    /**
     * Reads the handwriting written since the last pause and swaps it for text, in one undoable
     * step. Work happens off the main thread; nothing changes if the writing can't be read.
     */
    fun readHandwriting() {
        handler.removeCallbacks(readHandwriting)
        val strokes = boardView.controller.takeHandwriting()
        if (strokes.isEmpty()) return
        val camera = board.camera
        val viewport = boardView.controller.viewport
        val turn = iconTurn
        val angle = Math.toRadians(turn.toDouble())
        val c = cos(angle)
        val s = sin(angle)
        // Into an upright frame: undo the turn of the phone around the screen centre.
        val upright = strokes.map { stroke ->
            val p = Placement.of(stroke, camera, viewport)
            DoubleArray(stroke.points.size).also { out ->
                for (i in 0 until stroke.pointCount) {
                    val x =
                        p.mapX(stroke.points[2 * i].toDouble(), stroke.points[2 * i + 1].toDouble()) - viewport.centerX
                    val y =
                        p.mapY(stroke.points[2 * i].toDouble(), stroke.points[2 * i + 1].toDouble()) - viewport.centerY
                    out[2 * i] = c * x + s * y
                    out[2 * i + 1] = -s * x + c * y
                }
            }
        }
        worker.execute {
            loadRecognizer()
            val result = recognizer?.recognize(upright) ?: return@execute
            handler.post { placeRecognized(strokes, result, camera, viewport, turn) }
        }
    }

    private fun placeRecognized(
        strokes: List<Stroke>,
        result: RecognizedText,
        camera: Camera,
        viewport: Viewport,
        turn: Int,
    ) {
        // Skip if the writing changed meanwhile (undone or erased). The board may have moved: the
        // text is placed with the camera the writing was read with, so it lands where it was written.
        if (strokes.any { stroke -> board.items.none { it === stroke } }) return
        val paint = TextStyle.paint()
        val size = (result.capHeight / TextStyle.capHeightRatio(paint)).toFloat()
        paint.textSize = size
        val left = result.left
        val top = result.baseline + paint.fontMetrics.ascent
        val angle = Math.toRadians(turn.toDouble())
        val x = viewport.centerX + cos(angle) * left - sin(angle) * top
        val y = viewport.centerY + sin(angle) * left + cos(angle) * top
        val text = TextStyle.text(
            strokes.last().color,
            camera.screenToWorld(x, y, viewport),
            camera.zoomLog2,
            angle - camera.rotation,
            size,
            result.text,
        )
        board.replace(strokes, text)
        boardView.invalidate()
        showToolState()
    }

    private fun displayRotation(): Int {
        val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // The view's display never throws, unlike Context.getDisplay on odd contexts.
            window.decorView.display?.rotation ?: 0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        }
        return rotation * 90
    }

    private fun goFullScreen(root: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 15+ always draws edge to edge; Android 11-14 still need asking.
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            root.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    /** Height of the bottom strip where the system's swipe gestures start (0 if unknown). */
    private fun bottomGestureInset(insets: WindowInsets): Int = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            insets.getInsetsIgnoringVisibility(WindowInsets.Type.mandatorySystemGestures()).bottom
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
            @Suppress("DEPRECATION")
            insets.mandatorySystemGestureInsets.bottom
        else -> 0
    }

    /** Left, right and bottom space taken by system bars (shown or not) and display cutouts. */
    private fun safeInsets(insets: WindowInsets): IntArray = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bars = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
        val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
        intArrayOf(maxOf(bars.left, cutout.left), maxOf(bars.right, cutout.right), maxOf(bars.bottom, cutout.bottom))
    } else {
        @Suppress("DEPRECATION")
        intArrayOf(insets.stableInsetLeft, insets.stableInsetRight, insets.stableInsetBottom)
    }

    companion object {
        private const val GAP_DP = 12f
        private const val TURN_MS = 220L
        const val HANDWRITING_PAUSE_MS = 1000L

        /** Saving waits for this pause in changes, so drawing quickly doesn't write on every stroke. */
        const val SAVE_AFTER_MS = 1500L
        const val BOARD_FILE = "board.bin"
        const val PREFERENCES = "blackboard"
        const val WELCOMED = "welcomed"

        /** One saver for the whole app, so an old and a new activity never write at the same time. */
        private val saver: ExecutorService = Executors.newSingleThreadExecutor()

        /** Waits for saves already asked for to finish (for tests). */
        fun waitForSaves() {
            saver.submit {}.get(10, TimeUnit.SECONDS)
        }
        const val MODEL = "handwriting.bin"
    }
}
