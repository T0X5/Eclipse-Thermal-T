package com.eclipse.thermal

import android.content.Context
import android.text.Editable
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.OverScroller
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.view.doOnPreDraw
import kotlin.math.abs
import kotlin.math.roundToInt

private class TokenColor(private val palette: IntArray, private val kind: Int) :
    android.text.style.CharacterStyle() {
    override fun updateDrawState(tp: android.text.TextPaint) {
        tp.color = palette[kind]
    }
}

private val syntax =
    Regex("""(?m)^[ \t]*(?:\[[^\r\n\]]+\]|[#;][^\r\n]*|[A-Za-z_][\w.-]*(?=[ \t=]))""")

private val section = Regex("""(?m)^[ \t]*\[([^\]\r\n]+)]""")

class SmoothConfigText(context: Context) : EditText(context) {
    private var baseline = ""
    private var snapshot: String? = null
    private val headerVersion = mutableIntStateOf(0)
    private var headers: List<Pair<String, Int>>? = null
    private var breaks = 0
    private var onChanged: ((Boolean, Int) -> Unit)? = null
    private var changedStart = Int.MAX_VALUE
    private var changedEnd = 0

    internal fun documentText(): String = snapshot ?: editableText.toString().also { snapshot = it }

    internal fun sectionHeaders(): List<Pair<String, Int>> {
        headerVersion.intValue
        headers?.let {
            return it
        }
        val text = documentText()
        val match = section.toPattern().matcher(text)
        val result = ArrayList<Pair<String, Int>>()
        while (match.find()) {
            result.add(text.substring(match.start(1), match.end(1)) to match.start())
        }
        headers = result
        return result
    }

    internal fun markSaved(value: String) {
        baseline = value
        // 保存等待期间若有迟到的 IME 提交，不能把新内容误标成已保存。
        changedStart = 0
        changedEnd = length()
        reportChange(editableText)
    }

    private fun reportChange(data: Editable) {
        // 区间外的前缀与后缀未变；长度相同时只需精确核对区间内的字符。
        val dirty =
            data.length != baseline.length ||
                (snapshot !== baseline &&
                    (changedStart until changedEnd).any { data[it] != baseline[it] })
        if (!dirty) {
            snapshot = baseline
            changedStart = Int.MAX_VALUE
            changedEnd = 0
        }
        onChanged?.invoke(dirty, breaks + if (data.isNotEmpty() && data.last() != '\n') 1 else 0)
    }

    internal fun bindDocument(value: String, listener: (Boolean, Int) -> Unit) {
        setText(value)
        baseline = value
        snapshot = value
        breaks = value.count { it == '\n' }
        onChanged = listener
        reportChange(editableText)
        addTextChangedListener(
            object : TextWatcher {
                private var removed = 0

                override fun beforeTextChanged(
                    s: CharSequence,
                    start: Int,
                    count: Int,
                    after: Int,
                ) {
                    removed = 0
                    for (i in start until start + count) if (s[i] == '\n') removed++
                }

                override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                    snapshot = null
                    breaks -= removed
                    for (i in start until start + count) if (s[i] == '\n') breaks++
                    changedStart = minOf(changedStart, start)
                    changedEnd = maxOf(start + count, changedEnd + count - before)
                    paintStart = minOf(paintStart, start)
                    paintEnd = maxOf(start + count, paintEnd + count - before)
                    if (headers != null) {
                        headers = null
                        headerVersion.intValue++
                    }
                }

                override fun afterTextChanged(s: Editable) {
                    reportChange(s)
                    removeCallbacks(repaint)
                    postDelayed(repaint, 85)
                }
            }
        )
    }

    private val palette = IntArray(3)
    private var painted = false
    private var paintStart = Int.MAX_VALUE
    private var paintEnd = 0

    internal fun syntaxColors(title: Int, key: Int, comment: Int) {
        if (painted && title == palette[0] && key == palette[1] && comment == palette[2]) return
        palette[0] = title
        palette[1] = key
        palette[2] = comment
        if (!painted) {
            removeCallbacks(repaint)
            paintChunk(0, length())
            painted = true
        } else {
            // 只换配色不重新解析；重新设置同一批 span 以失效原生文本绘制缓存。
            val data = editableText
            for (span in data.getSpans(0, data.length, TokenColor::class.java)) {
                data.setSpan(
                    span,
                    data.getSpanStart(span),
                    data.getSpanEnd(span),
                    data.getSpanFlags(span),
                )
            }
            invalidate()
        }
    }

    private val repaint =
        object : Runnable {
            override fun run() {
                if (!isAttachedToWindow || paintStart == Int.MAX_VALUE) return
                if (isScrolling) {
                    postDelayed(this, 90)
                    return
                }
                val data = editableText
                var a = paintStart.coerceIn(0, data.length)
                var b = paintEnd.coerceIn(a, data.length)
                while (a > 0 && data[a - 1] != '\n') a--
                while (b < data.length && data[b] != '\n') b++
                paintChunk(a, b)
            }
        }

    private fun paintChunk(a: Int, end: Int) {
        val data = editableText
        // 只在完整行之间分帧，未绘制的尾部和后续编辑共用同一待更新区间。
        var b = a
        var lines = 0
        while (b < end) {
            if (data[b++] == '\n' && (++lines >= 64 || b - a >= 8192)) break
        }
        if (b < end) {
            paintStart = b
            paintEnd = end
            if (isAttachedToWindow) postOnAnimation(repaint)
        } else {
            paintStart = Int.MAX_VALUE
            paintEnd = 0
        }
        if (painted) {
            for (span in data.getSpans(a, b, TokenColor::class.java)) data.removeSpan(span)
        }
        if (a == b) return
        // Android Matcher 会将非 String 输入转成整串；只交给它待刷新的行。
        val slice =
            if (a == 0 && b == data.length) documentText() else TextUtils.substring(data, a, b)
        val match = syntax.toPattern().matcher(slice)
        while (match.find()) {
            var i = match.start()
            while (slice[i] == ' ' || slice[i] == '\t') i++
            val kind =
                when (slice[i]) {
                    '[' -> 0
                    '#',
                    ';' -> 2
                    else -> 1
                }
            data.setSpan(
                TokenColor(palette, kind),
                a + match.start(),
                a + match.end(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
    }

    var onEditorTap: (() -> Unit)? = null
    private var pendingOffset: Int? = null
    private var revision = 0

    private fun cancelPending() {
        pendingOffset = null
        revision++
    }

    // 原生光标手柄用窗口坐标，须等全屏布局完成后再定位。
    fun expandedLayout(full: Boolean) {
        if (!full) {
            cancelPending()
            return
        }
        val offset = pendingOffset ?: return
        pendingOffset = null
        val ticket = revision
        doOnPreDraw {
            if (ticket == revision && isAttachedToWindow && isEnabled) {
                if (!requestFocus()) return@doOnPreDraw
                val pos = offset.coerceIn(0, length())
                setSelection(pos)
                bringPointIntoView(pos)
                post {
                    if (ticket == revision && isAttachedToWindow && isEnabled && isFocused) {
                        context
                            .getSystemService(InputMethodManager::class.java)
                            ?.showSoftInput(this, 0)
                    }
                }
            }
        }
        invalidate()
    }

    private var stoppingFling = false
    private var tapCandidate = false
    private val fling = OverScroller(context)
    private val cfg = ViewConfiguration.get(context)
    private var tracker: VelocityTracker? = null
    private var startX = 0f
    private var startY = 0f
    private var anchorY = 0f
    private var anchorScroll = 0
    private var dragging = false
    private var nativeGesture = false
    val isScrolling
        get() = dragging || !fling.isFinished

    internal fun maxScrollY() =
        ((layout?.height ?: 0) + totalPaddingTop + totalPaddingBottom - height).coerceAtLeast(0)

    fun stopMotion() {
        cancelPending()
        fling.forceFinished(true)
        tapCandidate = false
        if (dragging) {
            dragging = false
            parent?.requestDisallowInterceptTouchEvent(false)
        }
        releaseTracker()
    }

    private fun cancelNative(event: MotionEvent) {
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        try {
            super.onTouchEvent(cancel)
        } finally {
            cancel.recycle()
        }
        cancelLongPress()
    }

    private fun releaseTracker() {
        tracker?.recycle()
        tracker = null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return super.onTouchEvent(event)
        if (tracker == null && event.actionMasked != MotionEvent.ACTION_DOWN) {
            if (
                event.actionMasked == MotionEvent.ACTION_UP ||
                    event.actionMasked == MotionEvent.ACTION_CANCEL
            )
                cancelNative(event)
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stoppingFling = !fling.isFinished
                stopMotion()
                tapCandidate = true
                startX = event.x
                startY = event.y
                nativeGesture =
                    hasSelection() || event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER
                tracker = VelocityTracker.obtain().also { it.addMovement(event) }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                tapCandidate = false
                if (!dragging) nativeGesture = true
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = event.y - startY
                val dx = event.x - startX
                if (abs(dy) > cfg.scaledTouchSlop || abs(dx) > cfg.scaledTouchSlop)
                    tapCandidate = false
                tracker?.addMovement(event)
                if (!dragging && !nativeGesture) {
                    if (
                        event.eventTime - event.downTime >=
                            ViewConfiguration.getLongPressTimeout() ||
                            hasSelection() ||
                            abs(dx) > cfg.scaledTouchSlop && abs(dx) > abs(dy)
                    )
                        nativeGesture = true
                    if (
                        !nativeGesture &&
                            abs(dy) > cfg.scaledTouchSlop &&
                            abs(dy) > abs(dx) &&
                            maxScrollY() > 0
                    ) {
                        cancelNative(event)
                        dragging = true
                        anchorY = startY + Math.copySign(cfg.scaledTouchSlop.toFloat(), dy)
                        anchorScroll = scrollY
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
                if (dragging) {
                    scrollTo(
                        scrollX,
                        (anchorScroll + anchorY - event.y).roundToInt().coerceIn(0, maxScrollY()),
                    )
                    return true
                }
            }
            MotionEvent.ACTION_POINTER_UP ->
                if (dragging && event.actionIndex == 0) {
                    anchorY = event.getY(1)
                    anchorScroll = scrollY
                    tracker?.clear()
                }
            MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    dragging = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        tracker?.let {
                            it.addMovement(event)
                            it.computeCurrentVelocity(
                                1000,
                                cfg.scaledMaximumFlingVelocity.toFloat(),
                            )
                            val speed = -it.yVelocity.roundToInt()
                            if (abs(speed) >= cfg.scaledMinimumFlingVelocity) {
                                fling.fling(0, scrollY, 0, speed, 0, 0, 0, maxScrollY())
                                postInvalidateOnAnimation()
                            }
                        }
                    }
                    releaseTracker()
                    return true
                }
                releaseTracker()
            }
        }
        if (dragging) return true
        val expand = onEditorTap
        if (
            event.actionMasked == MotionEvent.ACTION_UP &&
                tapCandidate &&
                !nativeGesture &&
                !hasSelection() &&
                event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout() &&
                abs(event.y - startY) <= cfg.scaledTouchSlop &&
                abs(event.x - startX) <= cfg.scaledTouchSlop
        ) {
            if (stoppingFling) {
                cancelNative(event)
                return true
            }
            if (expand == null) return super.onTouchEvent(event)
            val offset = getOffsetForPosition(event.x, event.y)
            if (offset >= 0) {
                cancelNative(event)
                pendingOffset = offset
                return performClick()
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        val expand = onEditorTap ?: return super.performClick()
        if (!isEnabled) return false
        if (pendingOffset == null) pendingOffset = selectionStart.coerceAtLeast(0)
        super.performClick()
        expand()
        return true
    }

    override fun computeScroll() {
        if (fling.computeScrollOffset()) {
            scrollTo(scrollX, fling.currY.coerceIn(0, maxScrollY()))
            postInvalidateOnAnimation()
        } else if (!dragging) super.computeScroll()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (paintStart != Int.MAX_VALUE) {
            removeCallbacks(repaint)
            postDelayed(repaint, 85)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(repaint)
        stopMotion()
        super.onDetachedFromWindow()
    }
}
