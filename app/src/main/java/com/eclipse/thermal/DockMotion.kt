package com.eclipse.thermal

import kotlin.math.*

/** Closed-form damped spring. Position and velocity survive target changes. */
internal class DockSpring(
    initial: Float,
    stiffness: Float,
    private val damping: Float,
    private val epsilon: Float = .001f,
) {
    private val omega = sqrt(stiffness)
    private val decay = omega * damping
    private val frequency = omega * sqrt(1f - damping * damping)
    private val springRate = omega * omega
    private val velocityEpsilon = epsilon * omega
    var value = initial
        private set

    var velocity = 0f
        private set

    fun advance(target: Float, dt: Float): Boolean {
        if (value == target && velocity == 0f) return false
        val x = value - target
        val envelope = exp(-decay * dt)
        val a = velocity + decay * x
        val cs = if (damping == 1f) 1f else cos(frequency * dt)
        val sn = if (damping == 1f) dt else sin(frequency * dt) / frequency
        val offset = envelope * (x * cs + a * sn)
        velocity = envelope * (velocity * cs - (decay * velocity + springRate * x) * sn)
        if (abs(offset) < epsilon && abs(velocity) < velocityEpsilon) {
            value = target
            velocity = 0f
            return false
        }
        value = target + offset
        return true
    }
}

internal class DockMotion(initial: Int, val count: Int) {
    val center = DockSpring(initial.toFloat(), 1000f, 1f)
    val press = DockSpring(0f, 1000f, 1f)
    val horizontal = DockSpring(0f, 250f, .60f)
    val vertical = DockSpring(0f, 250f, .70f)
    val shift = DockSpring(0f, 300f, 1f)
    val speed = DockSpring(0f, 300f, .50f, .01f)
    var target = initial.toFloat()
        private set

    var held = false
        private set

    private val span = (count - 1).coerceAtLeast(1)
    private var travel = 0f
    private var lifted = false
    private var holdTime = 0f

    fun down(index: Int) {
        held = true
        lifted = true
        holdTime = 0f
        travel = 0f
        target = index.toFloat()
    }

    fun dragBy(delta: Float) {
        target = (target + delta).coerceIn(0f, count - 1f)
        travel = (travel + delta / count).coerceIn(-1f, 1f)
    }

    fun settle(index: Int) {
        if (!held && target != index.toFloat()) {
            lifted = true
            holdTime = 0f
        }
        held = false
        target = index.toFloat()
        travel = 0f
    }

    fun tick(dt: Float): Boolean {
        val moving = center.advance(target, dt)
        holdTime += dt
        if (!held && holdTime >= .055f && abs(center.value - target) < .025f * span) lifted = false
        val to = if (lifted) 1f else 0f
        val p = press.advance(to, dt)
        val x = horizontal.advance(to, dt)
        val y = vertical.advance(to, dt)
        val r = shift.advance(travel * (2f - abs(travel)), dt)
        val v = speed.advance(center.velocity / span, dt)
        return moving || p || x || y || r || v || (!held && lifted)
    }

    val useRectClip: Boolean
        get() =
            press.value == 0f &&
                center.value == target &&
                horizontal.value == 0f &&
                vertical.value == 0f &&
                speed.value == 0f

    fun fraction(rtl: Boolean): Float {
        val at = center.value.coerceIn(0f, count - 1f)
        return ((if (rtl) count - 1f - at else at) + .5f) / count
    }

    fun lensWidth(liquid: Boolean): Float {
        val stretch = (speed.value * .075f).coerceIn(-.2f, .2f)
        return if (liquid) (1f + horizontal.value * (78f / 56f - 1f)) / (1f - stretch)
        else (1f + horizontal.value * .055f) / (1f - stretch * .34f)
    }

    fun lensHeight(liquid: Boolean): Float {
        val squeeze = (speed.value * .025f).coerceIn(-.2f, .2f)
        return if (liquid) (1f + vertical.value * (78f / 56f - 1f)) * (1f - squeeze)
        else (1f + vertical.value * .055f) * (1f - squeeze * .34f)
    }
}
