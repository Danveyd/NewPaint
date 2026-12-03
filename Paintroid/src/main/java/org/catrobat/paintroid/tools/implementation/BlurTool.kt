package org.catrobat.paintroid.tools.implementation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.view.View
import androidx.test.espresso.idling.CountingIdlingResource
import org.catrobat.paintroid.command.CommandManager
import org.catrobat.paintroid.tools.ContextCallback
import org.catrobat.paintroid.tools.ToolPaint
import org.catrobat.paintroid.tools.ToolType
import org.catrobat.paintroid.tools.Workspace
import org.catrobat.paintroid.tools.common.CommonBrushChangedListener
import org.catrobat.paintroid.tools.common.CommonBrushPreviewListener
import org.catrobat.paintroid.tools.helper.BlurProcessor
import org.catrobat.paintroid.tools.options.BlurToolOptionsView
import org.catrobat.paintroid.tools.options.ToolOptionsViewController
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

class BlurTool(
    private val blurToolOptionsView: BlurToolOptionsView,
    contextCallback: ContextCallback,
    toolOptionsViewController: ToolOptionsViewController,
    toolPaint: ToolPaint,
    workspace: Workspace,
    idlingResource: CountingIdlingResource,
    commandManager: CommandManager
) : BaseTool(contextCallback, toolOptionsViewController, toolPaint, workspace, idlingResource, commandManager) {
    override var drawTime: Long = 0
    override val toolType: ToolType get() = ToolType.BLUR

    private val lock = Any()
    private var sourceBitmap: Bitmap? = null
    private var workingBitmap: Bitmap? = null
    private var strokeMask: FloatArray? = null
    private val pointArray = mutableListOf<PointF>()
    private var blurStrength = 60
    private var lastBlurX = 0f
    private var lastBlurY = 0f
    private val previewCopyPaint = Paint().apply { isFilterBitmap = false }

    init {
        toolOptionsViewController.enable()
        blurToolOptionsView.setBrushChangedListener(CommonBrushChangedListener(this))
        blurToolOptionsView.setBrushPreviewListener(CommonBrushPreviewListener(toolPaint, toolType))
        blurToolOptionsView.setCurrentPaint(toolPaint.paint)
        blurToolOptionsView.setStrokeCapButtonChecked(toolPaint.strokeCap)
        blurToolOptionsView.setCallback(object : BlurToolOptionsView.Callback {
            override fun onStrengthChanged(strength: Int) {
                blurStrength = strength.coerceIn(1, 100)
            }
        })
    }

    fun hasActivePreview(): Boolean = synchronized(lock) { workingBitmap?.let { !it.isRecycled } == true }

    override fun handleDownAnimations(coordinate: PointF?) {
        if (toolOptionsViewController.isVisible) {
            if (blurToolOptionsView.getTopToolOptions().visibility == View.VISIBLE) {
                toolOptionsViewController.slideUp(blurToolOptionsView.getTopToolOptions(), willHide = true, showOptionsView = false)
            }
            if (blurToolOptionsView.getBottomToolOptions().visibility == View.VISIBLE) {
                toolOptionsViewController.slideDown(blurToolOptionsView.getBottomToolOptions(), willHide = true, showOptionsView = false)
            }
        }
    }

    override fun handleUpAnimations(coordinate: PointF?) {
        if (!toolOptionsViewController.isVisible) {
            if (blurToolOptionsView.getBottomToolOptions().visibility == View.INVISIBLE) {
                toolOptionsViewController.slideDown(blurToolOptionsView.getTopToolOptions(), willHide = false, showOptionsView = true)
                toolOptionsViewController.slideUp(blurToolOptionsView.getBottomToolOptions(), willHide = false, showOptionsView = true)
            }
        }
        super.handleUp(coordinate)
    }

    override fun handleDown(coordinate: PointF?): Boolean {
        coordinate ?: return false
        super.handleDown(coordinate)
        val layerBitmap = workspace.bitmapOfCurrentLayer ?: return false
        synchronized(lock) {
            sourceBitmap?.recycle()
            workingBitmap?.recycle()
            sourceBitmap = layerBitmap.copy(Bitmap.Config.ARGB_8888, false)
            workingBitmap = layerBitmap.copy(Bitmap.Config.ARGB_8888, true)
            val mask = FloatArray(layerBitmap.width * layerBitmap.height)
            strokeMask = mask
            pointArray.clear()
            pointArray.add(PointF(coordinate.x, coordinate.y))
            lastBlurX = coordinate.x
            lastBlurY = coordinate.y
            val src = sourceBitmap
            val dst = workingBitmap
            if (src != null && dst != null) {
                val radius = max(2, (toolPaint.strokeWidth * 0.5f).toInt())
                val kernel = ((blurStrength / 100f) * 10f + 1f).toInt().coerceIn(1, 11)
                val alpha = 0.35f + 0.65f * (blurStrength / 100f)
                BlurProcessor.applyBlurAtPoint(src, dst, mask, coordinate.x, coordinate.y, radius, kernel, alpha, toolPaint.strokeCap)
            }
        }
        return true
    }

    override fun handleMove(coordinate: PointF?, shouldAnimate: Boolean): Boolean {
        coordinate ?: return false
        super.handleMove(coordinate, shouldAnimate)
        if (shouldAnimate) handleDownAnimations(coordinate)
        synchronized(lock) {
            val src = sourceBitmap ?: return false
            val dst = workingBitmap ?: return false
            val mask = strokeMask ?: return false
            val radius = max(2, (toolPaint.strokeWidth * 0.5f).toInt())
            val minStep = max(2f, radius * 0.35f)
            val dist = hypot(coordinate.x - lastBlurX, coordinate.y - lastBlurY)
            if (dist < minStep) return true
            pointArray.add(PointF(coordinate.x, coordinate.y))
            val kernel = ((blurStrength / 100f) * 10f + 1f).toInt().coerceIn(1, 11)
            val alpha = 0.35f + 0.65f * (blurStrength / 100f)
            val steps = max(1, ceil((dist / minStep).toDouble()).toInt())
            for (s in 1..steps) {
                val t = s.toFloat() / steps
                BlurProcessor.applyBlurAtPoint(
                    src, dst, mask,
                    lastBlurX + (coordinate.x - lastBlurX) * t,
                    lastBlurY + (coordinate.y - lastBlurY) * t,
                    radius, kernel, alpha, toolPaint.strokeCap
                )
            }
            lastBlurX = coordinate.x
            lastBlurY = coordinate.y
        }
        return true
    }

    override fun handleUp(coordinate: PointF?): Boolean {
        coordinate ?: return false
        handleUpAnimations(coordinate)
        val pathCopy = synchronized(lock) {
            if (pointArray.isEmpty()) return false
            pointArray.add(PointF(coordinate.x, coordinate.y))
            pointArray.mapTo(mutableListOf()) { PointF(it.x, it.y) }
        }
        val cmd = commandFactory.createBlurPathCommand(pathCopy, toolPaint.strokeWidth, blurStrength, toolPaint.strokeCap)
        commandManager.addCommand(cmd)
        return true
    }

    override fun draw(canvas: Canvas) {
        synchronized(lock) {
            val bmp = workingBitmap
            if (bmp != null && !bmp.isRecycled) {
                canvas.save()
                canvas.clipRect(0, 0, workspace.width, workspace.height)
                canvas.drawBitmap(bmp, 0f, 0f, previewCopyPaint)
                canvas.restore()
            }
        }
    }

    override fun resetInternalState() {
        synchronized(lock) {
            sourceBitmap?.recycle()
            sourceBitmap = null
            workingBitmap?.recycle()
            workingBitmap = null
            strokeMask = null
            pointArray.clear()
        }
    }

    override fun toolPositionCoordinates(coordinate: PointF): PointF = coordinate
}
