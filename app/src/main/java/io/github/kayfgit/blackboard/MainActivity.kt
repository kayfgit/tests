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

/** The whole app: a full-screen board with a strip of chalk colors at the bottom. */
class MainActivity : Activity() {
    lateinit var board: Board
        private set
    lateinit var boardView: BoardView
        private set
    lateinit var palette: PaletteView
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Survive anything that recreates the activity without killing the app (e.g. resizing in split screen).
        board = lastNonConfigurationInstance as? Board ?: Board()
        boardView = BoardView(this, board)
        palette = PaletteView(this, Chalk.colors, board.color) { board.color = it }

        val margin = (PALETTE_MARGIN_DP * resources.displayMetrics.density).toInt()
        val root = FrameLayout(this)
        root.addView(
            boardView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        root.addView(
            palette,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            ).apply { bottomMargin = margin },
        )
        setContentView(root)
        goFullScreen(root)
        // Keep the colors clear of the navigation bar and cutouts, even while the bars peek in.
        palette.setOnApplyWindowInsetsListener { view, insets ->
            val params = view.layoutParams as FrameLayout.LayoutParams
            params.bottomMargin = margin + bottomInset(insets)
            view.layoutParams = params
            insets
        }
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

    private fun bottomInset(insets: WindowInsets): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        maxOf(
            insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()).bottom,
            insets.getInsets(WindowInsets.Type.displayCutout()).bottom,
        )
    } else {
        @Suppress("DEPRECATION")
        insets.stableInsetBottom
    }

    override fun onRetainNonConfigurationInstance(): Any = board

    private companion object {
        const val PALETTE_MARGIN_DP = 16f
    }
}
