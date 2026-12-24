package io.github.lv0rd.tinreader.reader

import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.OverScroller
import androidx.viewpager.widget.ViewPager
import kotlin.math.abs

/**
 * Scrolls from one chapter straight into the next, as if the book were one long page.
 *
 * Readium keeps each chapter in its own web view, side by side in a pager. Near the end of a chapter this
 * places the next one directly under it, moves both together, and makes the next chapter the current one
 * when it fills more than half the screen. All vertical scrolling goes through [scrollBy], so drags, flings,
 * auto scroll and the volume keys behave the same across a chapter border.
 */
class SeamlessScroller(
    context: Context,
    private val root: () -> View?,
    /** Reading-order position of the chapter file shown by a web view, or -1. */
    private val indexOf: (WebView) -> Int,
    /** Text is being selected: leave drags to the selection. */
    private val selecting: () -> Boolean,
) {
    private val config = ViewConfiguration.get(context)
    private val slop = config.scaledTouchSlop
    private val minFling = config.scaledMinimumFlingVelocity.toFloat()
    private val maxFling = config.scaledMaximumFlingVelocity.toFloat()
    private val longPress = ViewConfiguration.getLongPressTimeout().toLong()
    private val scroller = OverScroller(context)
    private var scrollerY = 0

    /** How far the border has moved in: > 0, the next chapter shows below; < 0, the previous one above. */
    private var seam = 0
    private var committing = false
    private var pager: ViewPager? = null
    private var velocity: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var tracking = false
    private var dragging = false
    private var stoppedFling = false

    private val pageListener = object : ViewPager.SimpleOnPageChangeListener() {
        // Something else moved to another chapter (contents, a link, a swipe): start clean there.
        override fun onPageSelected(position: Int) { if (!committing) reset() }
    }

    private class Page(val view: View, val web: WebView, val index: Int)

    private fun findPager(): ViewPager? {
        pager?.let { if (it.isAttachedToWindow) return it }
        fun find(v: View?): ViewPager? {
            if (v is ViewPager) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        return find(root())?.also {
            pager = it
            seam = 0
            it.addOnPageChangeListener(pageListener)
        }
    }

    private fun findWeb(v: View): WebView? {
        if (v is WebView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findWeb(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun page(p: ViewPager, index: Int): Page? {
        for (i in 0 until p.childCount) {
            val child = p.getChildAt(i)
            val web = findWeb(child) ?: continue
            if (indexOf(web) == index) return Page(child, web, index)
        }
        return null
    }

    /** A neighbour that has finished loading (Readium hides a chapter until it's laid out). */
    private fun ready(p: ViewPager, index: Int) = page(p, index)?.takeIf { it.web.visibility == View.VISIBLE && it.web.height > 0 }

    private val rangeMethod by lazy { View::class.java.getDeclaredMethod("computeVerticalScrollRange").apply { isAccessible = true } }

    private fun maxScroll(web: WebView): Int {
        val range = runCatching { rangeMethod.invoke(web) as Int }.getOrElse {
            @Suppress("DEPRECATION") (web.contentHeight * web.scale).toInt()
        }
        return (range - web.height).coerceAtLeast(0)
    }

    /** Scrolls the book by [dy] pixels (down is positive). Returns false at the very start or end. */
    fun scrollBy(dy: Int): Boolean {
        val p = findPager() ?: return false
        val h = p.height
        if (h <= 0 || dy == 0) return dy == 0
        var rest = dy
        var guard = 0
        while (rest != 0 && guard++ < 24) {
            val cur = page(p, p.currentItem) ?: break
            if (rest > 0) {
                if (seam < 0) {
                    val t = minOf(-seam, rest); seam += t; rest -= t; continue
                }
                if (seam == 0) {
                    val t = minOf(maxScroll(cur.web) - cur.web.scrollY, rest)
                    if (t > 0) { cur.web.scrollBy(0, t); rest -= t; continue }
                }
                val next = ready(p, cur.index + 1) ?: break
                if (seam == 0 && next.web.scrollY != 0) next.web.scrollTo(0, 0)
                val t = minOf(rest, h / 2 + 1 - seam)
                seam += t; rest -= t
                if (seam > h / 2) commit(p, cur.index + 1, seam - h)
            } else {
                if (seam > 0) {
                    val t = minOf(seam, -rest); seam -= t; rest += t; continue
                }
                if (seam == 0) {
                    val t = minOf(cur.web.scrollY, -rest)
                    if (t > 0) { cur.web.scrollBy(0, -t); rest += t; continue }
                }
                val prev = ready(p, cur.index - 1) ?: break
                if (seam == 0) maxScroll(prev.web).let { if (prev.web.scrollY != it) prev.web.scrollTo(0, it) }
                val t = minOf(-rest, h / 2 + 1 + seam)
                seam -= t; rest += t
                if (-seam > h / 2) commit(p, cur.index - 1, seam + h)
            }
        }
        place(p)
        return rest != dy
    }

    private fun commit(p: ViewPager, index: Int, newSeam: Int) {
        committing = true
        p.setCurrentItem(index, false)
        committing = false
        seam = newSeam
    }

    private fun place(p: ViewPager) {
        val cur = page(p, p.currentItem) ?: return
        val h = p.height
        val neighbour = when {
            seam > 0 -> page(p, cur.index + 1)
            seam < 0 -> page(p, cur.index - 1)
            else -> null
        }
        for (i in 0 until p.childCount) {
            val v = p.getChildAt(i)
            when (v) {
                cur.view -> { v.translationX = 0f; v.translationY = -seam.toFloat() }
                neighbour?.view -> {
                    v.translationX = (cur.view.left - v.left).toFloat()
                    v.translationY = (if (seam > 0) h - seam else -h - seam).toFloat()
                }
                else -> { v.translationX = 0f; v.translationY = 0f }
            }
        }
    }

    /** Puts the chapters back in their normal places. Call before jumping somewhere. */
    fun reset() {
        stopFling()
        seam = 0
        pager?.let { p -> for (i in 0 until p.childCount) p.getChildAt(i).apply { translationX = 0f; translationY = 0f } }
    }

    private fun stopFling() { scroller.forceFinished(true) }

    private val step = object : Runnable {
        override fun run() {
            if (!scroller.computeScrollOffset()) return
            val y = scroller.currY
            val moved = scrollBy(y - scrollerY)
            scrollerY = y
            if (!moved && !scroller.isFinished) {
                // Either the book ends here, or the next chapter is still loading.
                stopFling()
                return
            }
            root()?.postOnAnimation(this)
        }
    }

    /** One screenful up or down (volume keys, edge taps). */
    fun page(dir: Int, animated: Boolean) {
        val p = findPager() ?: return
        val distance = (p.height * 0.88f).toInt() * dir
        stopFling()
        if (!animated) { scrollBy(distance); return }
        scrollerY = 0
        scroller.startScroll(0, 0, 0, distance, 260)
        root()?.postOnAnimation(step)
    }

    /**
     * Watches touches before the page does. Returns true once a vertical drag is ours; [cancel] then has to
     * send the page an ACTION_CANCEL, so it doesn't also scroll or see a tap.
     */
    fun onTouch(ev: MotionEvent, canStart: Boolean, cancel: () -> Unit): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stoppedFling = !scroller.isFinished
                stopFling()
                dragging = false
                tracking = canStart
                downX = ev.rawX; downY = ev.rawY; lastY = ev.rawY
                velocity?.recycle()
                velocity = VelocityTracker.obtain().also { track(it, ev) }
                if (tracking) focusTouched(ev)
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (!dragging) tracking = false
            MotionEvent.ACTION_MOVE -> {
                if (!tracking) return dragging
                velocity?.let { track(it, ev) }
                val dy = ev.rawY - downY
                if (!dragging) {
                    val held = ev.eventTime - ev.downTime > longPress
                    if (held && selecting()) { tracking = false; return false }
                    if (abs(ev.rawX - downX) > slop && abs(ev.rawX - downX) > abs(dy)) { tracking = false; return false }
                    if (abs(dy) <= slop) return false
                    dragging = true
                    cancel()
                    lastY = downY + if (dy > 0) slop else -slop
                }
                val delta = (lastY - ev.rawY).toInt()
                if (delta != 0) { scrollBy(delta); lastY -= delta }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val was = dragging
                if (was) {
                    velocity?.let { track(it, ev); it.computeCurrentVelocity(1000, maxFling) }
                    val v = velocity?.yVelocity ?: 0f
                    if (abs(v) > minFling) {
                        scrollerY = 0
                        scroller.fling(0, 0, 0, -v.toInt(), 0, 0, Int.MIN_VALUE, Int.MAX_VALUE)
                        root()?.postOnAnimation(step)
                    }
                } else if (stoppedFling && tracking) {
                    // A tap that only stopped the page from moving shouldn't open the menus too.
                    cancel()
                    end()
                    return true
                }
                end()
                return was
            }
            MotionEvent.ACTION_CANCEL -> { val was = dragging; end(); return was }
        }
        return dragging
    }

    // Raw coordinates: the page itself moves under the finger.
    private fun track(t: VelocityTracker, ev: MotionEvent) {
        val copy = MotionEvent.obtain(ev)
        copy.setLocation(ev.rawX, ev.rawY)
        t.addMovement(copy)
        copy.recycle()
    }

    private fun end() {
        tracking = false; dragging = false; stoppedFling = false
        velocity?.recycle(); velocity = null
    }

    /** With two chapters on screen, the one you touch becomes the current one, so selecting and tapping work in it. */
    private fun focusTouched(ev: MotionEvent) {
        if (seam == 0) return
        val p = findPager() ?: return
        val at = IntArray(2).also(p::getLocationOnScreen)
        val y = ev.rawY - at[1]
        val h = p.height
        if (seam > 0 && y > h - seam) { commit(p, p.currentItem + 1, seam - h); place(p) }
        else if (seam < 0 && y < -seam) { commit(p, p.currentItem - 1, seam + h); place(p) }
    }
}
