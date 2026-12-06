package io.github.kayfgit.blackboard

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import kotlin.math.cos
import kotlin.math.sin

/**
 * Typing on the board: an invisible-frame text input placed right where the text will be, in
 * the chalk's color and size. Committing turns it into a [TextItem] (an undoable step).
 */
class TextEditor(
    private val context: Context,
    private val host: FrameLayout,
    private val boardView: BoardView,
    private val onDone: () -> Unit,
) {
    private val board get() = boardView.board
    private var input: EditText? = null
    private var editing: TextItem? = null

    /** New text: where its box's top-left corner goes (screen) and its turn and size. */
    private var origin = ScreenPoint(0.0, 0.0)
    private var turnDegrees = 0
    private var size = 0f

    val isOpen: Boolean get() = input != null

    /** The text being typed so far (for tests). */
    val text: String get() = input?.text?.toString().orEmpty()

    /** The underlying input, while open. */
    val view: EditText? get() = input

    /** New text, with the first line's middle-left at screen ([x], [y]), upright for [turn]. */
    fun open(x: Double, y: Double, turn: Int) {
        commit()
        editing = null
        turnDegrees = turn
        size = board.thickness * boardView.controller.density * TextStyle.SIZE_PER_THICKNESS
        // Put the tap at the vertical middle of the first line, measured along the turned text.
        val half = TextStyle.paint().apply { textSize = size }.fontSpacing / 2
        val angle = Math.toRadians(turn.toDouble())
        origin = ScreenPoint(x + half * sin(angle), y - half * cos(angle))
        show("", board.color, size, origin, turn.toFloat())
    }

    /** Edits an existing text item in place. */
    fun edit(item: TextItem) {
        commit()
        editing = item
        val placement = Placement.of(item, board.camera, boardView.controller.viewport)
        val screenSize = (item.size * placement.ratio).toFloat().coerceIn(MIN_EDIT_PX, MAX_EDIT_PX)
        show(
            item.text,
            item.color,
            screenSize,
            ScreenPoint(placement.x, placement.y),
            Math.toDegrees(placement.rotation).toFloat(),
        )
        boardView.hiddenItem = item
    }

    /** Applies a newly picked chalk to the text being typed. */
    fun setColor(color: Int) {
        input?.let {
            it.setTextColor(color)
            it.setHintTextColor(Color.argb(HINT_ALPHA, Color.red(color), Color.green(color), Color.blue(color)))
        }
    }

    /** Finishes typing: adds, changes or (if emptied) removes the text. Safe to call when closed. */
    fun commit() {
        val input = input ?: return
        val typed = input.text.toString().trimEnd()
        val color = input.currentTextColor
        val old = editing
        close()
        if (old == null) {
            if (typed.isBlank()) return
            val camera = board.camera
            board.add(
                TextStyle.text(
                    color,
                    camera.screenToWorld(origin.x, origin.y, boardView.controller.viewport),
                    camera.zoomLog2,
                    Math.toRadians(turnDegrees.toDouble()) - camera.rotation,
                    size,
                    typed,
                ),
            )
        } else if (typed.isBlank()) {
            board.replace(listOf(old), null)
        } else if (typed != old.text || color != old.color) {
            val (width, height) = TextStyle.measure(typed, old.size)
            board.replace(
                listOf(old),
                TextItem(color, old.anchor, old.zoomLog2, old.rotation, old.size, typed, width, height),
            )
        }
        boardView.invalidate()
        onDone()
    }

    /** The text item under a screen point, topmost first, if any. */
    fun textAt(x: Double, y: Double): TextItem? {
        val viewport = boardView.controller.viewport
        for (item in board.items.asReversed()) {
            if (item !is TextItem) continue
            val p = Placement.of(item, board.camera, viewport)
            if (!p.ratio.isFinite() || p.ratio == 0.0) continue
            val dx = x - p.x
            val dy = y - p.y
            val lx = (p.cos * dx + p.sin * dy) / p.ratio
            val ly = (-p.sin * dx + p.cos * dy) / p.ratio
            if (item.contains(lx, ly, slop = TAP_SLOP_PX / p.ratio)) return item
        }
        return null
    }

    private fun show(initial: String, color: Int, textSizePx: Float, at: ScreenPoint, rotation: Float) {
        val edit = EditText(context).apply {
            background = null
            setPadding(0, 0, 0, 0)
            includeFontPadding = false
            typeface = TextStyle.paint().typeface
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textSizePx)
            setTextColor(color)
            setHint(R.string.type_here)
            setHintTextColor(Color.argb(HINT_ALPHA, Color.red(color), Color.green(color), Color.blue(color)))
            highlightColor = Color.argb(HIGHLIGHT_ALPHA, Color.red(color), Color.green(color), Color.blue(color))
            // No cursor drawable means the cursor is drawn in the text's own color.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) textCursorDrawable = null
            isSingleLine = true
            inputType =
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
            imeOptions =
                EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            setText(initial)
            setSelection(initial.length)
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_DONE) {
                    commit()
                    true
                } else {
                    false
                }
            }
            pivotX = 0f
            pivotY = 0f
            this.rotation = rotation
            translationX = at.x.toFloat()
            translationY = at.y.toFloat()
        }
        host.addView(
            edit,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        input = edit
        edit.requestFocus()
        edit.post {
            context.getSystemService(
                InputMethodManager::class.java,
            )?.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun close() {
        val input = input ?: return
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(input.windowToken, 0)
        host.removeView(input)
        this.input = null
        editing = null
        boardView.hiddenItem = null
    }

    private companion object {
        const val HINT_ALPHA = 90
        const val HIGHLIGHT_ALPHA = 80
        const val MIN_EDIT_PX = 24f
        const val MAX_EDIT_PX = 400f
        const val TAP_SLOP_PX = 12.0
    }
}
