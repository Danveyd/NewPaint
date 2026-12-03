package org.catrobat.paintroid.tools.helper

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

object BlurProcessor {
    fun applyBlurAlongPath(
        sourceBitmap: Bitmap,
        destBitmap: Bitmap,
        points: List<PointF>,
        brushDiameter: Float,
        strengthPercent: Int,
        cap: Paint.Cap
    ) {
        if (points.isEmpty() || sourceBitmap.isRecycled || destBitmap.isRecycled) return
        val w = sourceBitmap.width
        val h = sourceBitmap.height
        val mask = FloatArray(w * h)
        val radius = max(2, (brushDiameter * 0.5f).toInt())
        val kernelRadius = ((strengthPercent.coerceIn(1, 100) / 100f) * 10f + 1f).toInt().coerceIn(1, 11)
        val strengthAlpha = (0.35f + 0.65f * (strengthPercent.coerceIn(1, 100) / 100f))
        val stepDist = max(2f, radius * 0.35f)

        applyBlurAtPoint(sourceBitmap, destBitmap, mask, points[0].x, points[0].y, radius, kernelRadius, strengthAlpha, cap)
        var lastX = points[0].x
        var lastY = points[0].y
        for (i in 1 until points.size) {
            val px = points[i].x
            val py = points[i].y
            val dist = hypot(px - lastX, py - lastY)
            if (dist < stepDist) continue
            val steps = max(1, ceil((dist / stepDist).toDouble()).toInt())
            for (s in 1..steps) {
                val t = s.toFloat() / steps
                applyBlurAtPoint(sourceBitmap, destBitmap, mask, lastX + (px - lastX) * t, lastY + (py - lastY) * t, radius, kernelRadius, strengthAlpha, cap)
            }
            lastX = px
            lastY = py
        }
    }

    fun applyBlurAtPoint(
        sourceBitmap: Bitmap,
        destBitmap: Bitmap,
        strokeMask: FloatArray,
        cx: Float,
        cy: Float,
        brushRadius: Int,
        kernelRadius: Int,
        strength: Float,
        cap: Paint.Cap
    ) {
        val bw = sourceBitmap.width
        val bh = sourceBitmap.height
        val pad = brushRadius + kernelRadius + 1
        val left = max(0, (cx - pad).toInt())
        val top = max(0, (cy - pad).toInt())
        val right = min(bw, (cx + pad + 1).toInt())
        val bottom = min(bh, (cy + pad + 1).toInt())
        val w = right - left
        val h = bottom - top
        if (w <= 1 || h <= 1) return

        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        sourceBitmap.getPixels(src, 0, w, left, top, w, h)
        destBitmap.getPixels(dst, 0, w, left, top, w, h)

        val tmpA = IntArray(w * h)
        val tmpR = IntArray(w * h)
        val tmpG = IntArray(w * h)
        val tmpB = IntArray(w * h)

        val div = kernelRadius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var aSum = 0; var rSum = 0; var gSum = 0; var bSum = 0
            for (k in -kernelRadius..kernelRadius) {
                val p = src[row + k.coerceIn(0, w - 1)]
                val a = (p ushr 24) and 0xFF
                aSum += a
                rSum += ((p ushr 16) and 0xFF) * a
                gSum += ((p ushr 8) and 0xFF) * a
                bSum += (p and 0xFF) * a
            }
            for (x in 0 until w) {
                val i = row + x
                tmpA[i] = aSum / div
                tmpR[i] = rSum / div
                tmpG[i] = gSum / div
                tmpB[i] = bSum / div

                val pAdd = src[row + (x + kernelRadius + 1).coerceAtMost(w - 1)]
                val pRem = src[row + (x - kernelRadius).coerceAtLeast(0)]
                val aAdd = (pAdd ushr 24) and 0xFF
                val aRem = (pRem ushr 24) and 0xFF
                aSum += aAdd - aRem
                rSum += ((pAdd ushr 16) and 0xFF) * aAdd - ((pRem ushr 16) and 0xFF) * aRem
                gSum += ((pAdd ushr 8) and 0xFF) * aAdd - ((pRem ushr 8) and 0xFF) * aRem
                bSum += (pAdd and 0xFF) * aAdd - (pRem and 0xFF) * aRem
            }
        }

        val rSq = (brushRadius * brushRadius).toFloat()
        val isRound = cap == Paint.Cap.ROUND
        var changed = false
        for (x in 0 until w) {
            var aSum = 0L; var rSum = 0L; var gSum = 0L; var bSum = 0L
            for (k in -kernelRadius..kernelRadius) {
                val idx = k.coerceIn(0, h - 1) * w + x
                aSum += tmpA[idx]
                rSum += tmpR[idx]
                gSum += tmpG[idx]
                bSum += tmpB[idx]
            }
            for (y in 0 until h) {
                val idx = y * w + x
                val gx = left + x - cx
                val gy = top + y - cy
                val newWeight = if (isRound) {
                    val dSq = gx * gx + gy * gy
                    if (dSq >= rSq) 0f else (1f - (dSq / rSq) * 0.55f) * strength
                } else {
                    if (abs(gx) <= brushRadius && abs(gy) <= brushRadius) strength else 0f
                }
                val maskIdx = (top + y) * bw + (left + x)
                if (newWeight > strokeMask[maskIdx]) {
                    strokeMask[maskIdx] = newWeight
                    val orig = src[idx]
                    val oa = (orig ushr 24) and 0xFF
                    val or = (orig ushr 16) and 0xFF
                    val og = (orig ushr 8) and 0xFF
                    val ob = orig and 0xFF

                    val ba = (aSum / div).toInt()
                    val br: Int; val bg: Int; val bb: Int
                    if (aSum > 0L) {
                        br = (rSum / aSum).toInt().coerceIn(0, 255)
                        bg = (gSum / aSum).toInt().coerceIn(0, 255)
                        bb = (bSum / aSum).toInt().coerceIn(0, 255)
                    } else {
                        br = or; bg = og; bb = ob
                    }

                    val oaPremR = or * oa; val oaPremG = og * oa; val oaPremB = ob * oa
                    val baPremR = br * ba; val baPremG = bg * ba; val baPremB = bb * ba
                    val outA = (oa + (ba - oa) * newWeight).toInt().coerceIn(0, 255)
                    val nr: Int; val ng: Int; val nb: Int
                    if (outA > 0) {
                        nr = ((oaPremR + (baPremR - oaPremR) * newWeight) / outA).toInt().coerceIn(0, 255)
                        ng = ((oaPremG + (baPremG - oaPremG) * newWeight) / outA).toInt().coerceIn(0, 255)
                        nb = ((oaPremB + (baPremB - oaPremB) * newWeight) / outA).toInt().coerceIn(0, 255)
                    } else {
                        nr = 0; ng = 0; nb = 0
                    }
                    dst[idx] = (outA shl 24) or (nr shl 16) or (ng shl 8) or nb
                    changed = true
                }
                val addIdx = (y + kernelRadius + 1).coerceAtMost(h - 1) * w + x
                val remIdx = (y - kernelRadius).coerceAtLeast(0) * w + x
                aSum += tmpA[addIdx] - tmpA[remIdx]
                rSum += tmpR[addIdx] - tmpR[remIdx]
                gSum += tmpG[addIdx] - tmpG[remIdx]
                bSum += tmpB[addIdx] - tmpB[remIdx]
            }
        }
        if (changed) destBitmap.setPixels(dst, 0, w, left, top, w, h)
    }
}
