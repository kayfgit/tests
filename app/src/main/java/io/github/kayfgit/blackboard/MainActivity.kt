package io.github.kayfgit.blackboard

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * The whole app: a full-screen board, the toolbar at the bottom (hand, colors, undo) and, above
 * its right end, buttons to go back to the start of the board and to hide or show the tools.
 */
class MainActivity : Activity() {
    lateinit var board: Board
        private set
    lateinit var boardView: BoardView
        private set
    lateinit var toolbar: ToolbarView
        private set
    lateinit var homeButton: RoundButton
        private set
    lateinit var toggleButton: RoundButton
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Survive anything that recreates the activity without killing the app (e.g. resizing in split screen).
        board = lastNonConfigurationInstance as? Board ?: Board()
        boardView = BoardView(this, board).apply { onBoardChanged = ::showToolState }
        toolbar = ToolbarView(
            this,
            Chalk.colors,
            onHand = {
                board.tool = if (board.tool == Tool.PAN) Tool.DRAW else Tool.PAN
                showToolState()
            },
            onColor = { color ->
                board.color = color
                board.tool = Tool.DRAW
                showToolState()
            },
            onUndo = {
                if (board.undo()) boardView.invalidate()
                showToolState()
            },
        )
        homeButton =
            RoundButton(this, getDrawable(R.drawable.ic_home), description = getString(R.string.home), floating = true)
        homeButton.setOnClickListener {
            board.goHome()
            boardView.invalidate()
        }
        toggleButton = RoundButton(this, description = getString(R.string.hide_tools), floating = true)
        toggleButton.setOnClickListener {
            board.toolsVisible = !board.toolsVisible
            showToolsVisibility()
        }

        val dp = resources.displayMetrics.density
        val gap = (GAP_DP * dp).toInt()
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fun corner() = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                gravity = Gravity.END
                marginEnd = gap
                bottomMargin = gap
            }
            addView(homeButton, corner())
            addView(toggleButton, corner())
            addView(
                toolbar,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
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
        setContentView(root)
        goFullScreen(root)
        // Keep the controls clear of the navigation bar and cutouts, even while the bars peek in.
        controls.setOnApplyWindowInsetsListener { view, insets ->
            val safe = safeInsets(insets)
            view.setPadding(safe[0], 0, safe[1], gap + safe[2])
            insets
        }
        showToolState()
        showToolsVisibility()
    }

    private fun showToolState() = toolbar.show(board.tool, board.color, board.canUndo)

    private fun showToolsVisibility() {
        val visible = board.toolsVisible
        toolbar.visibility = if (visible) View.VISIBLE else View.GONE
        homeButton.visibility = if (visible) View.VISIBLE else View.GONE
        toggleButton.icon = getDrawable(if (visible) R.drawable.ic_hide_tools else R.drawable.ic_show_tools)
        toggleButton.contentDescription = getString(if (visible) R.string.hide_tools else R.string.show_tools)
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

    /** Left, right and bottom space taken by system bars (shown or not) and display cutouts. */
    private fun safeInsets(insets: WindowInsets): IntArray = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bars = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
        val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
        intArrayOf(maxOf(bars.left, cutout.left), maxOf(bars.right, cutout.right), maxOf(bars.bottom, cutout.bottom))
    } else {
        @Suppress("DEPRECATION")
        intArrayOf(insets.stableInsetLeft, insets.stableInsetRight, insets.stableInsetBottom)
    }

    override fun onRetainNonConfigurationInstance(): Any = board

    private companion object {
        const val GAP_DP = 12f
    }
}
