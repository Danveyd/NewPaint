package org.catrobat.paintroid.tools.implementation

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PointF
import android.view.View
import androidx.test.espresso.idling.CountingIdlingResource
import org.catrobat.paintroid.command.CommandManager
import org.catrobat.paintroid.command.serialization.SerializablePath
import org.catrobat.paintroid.tools.ContextCallback
import org.catrobat.paintroid.tools.Tool.StateChange
import org.catrobat.paintroid.tools.ToolPaint
import org.catrobat.paintroid.tools.ToolType
import org.catrobat.paintroid.tools.Workspace
import org.catrobat.paintroid.tools.common.CommonBrushChangedListener
import org.catrobat.paintroid.tools.common.CommonBrushPreviewListener
import org.catrobat.paintroid.tools.common.MOVE_TOLERANCE
import org.catrobat.paintroid.tools.helper.AdvancedSettingsAlgorithms
import org.catrobat.paintroid.tools.helper.AdvancedSettingsAlgorithms.smoothing
import org.catrobat.paintroid.tools.helper.AdvancedSettingsAlgorithms.threshold
import org.catrobat.paintroid.tools.options.BrushToolOptionsView
import org.catrobat.paintroid.tools.options.ToolOptionsViewController
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

open class BrushTool(
    val brushToolOptionsView: BrushToolOptionsView,
    contextCallback: ContextCallback,
    toolOptionsViewController: ToolOptionsViewController,
    toolPaint: ToolPaint,
    workspace: Workspace,
    idlingResource: CountingIdlingResource,
    commandManager: CommandManager,
    override var drawTime: Long
) : BaseTool(contextCallback, toolOptionsViewController, toolPaint, workspace, idlingResource, commandManager) {
    protected open val previewPaint: Paint
        get() = toolPaint.previewPaint

    protected open val bitmapPaint: Paint
        get() = toolPaint.paint

    override val toolType: ToolType
        get() = ToolType.BRUSH

    @JvmField
    var pathToDraw: SerializablePath = SerializablePath()
    var initialEventCoordinate: PointF? = null
    private var pathInsideBitmap = false
    private val drawToolMovedDistance = PointF(0f, 0f)
    val pointArray = mutableListOf<PointF>()

    private val pathLock = Any()
    private val renderPathSnapshot = Path()
    private val dashedPaint = Paint()
    private val dashSegment = Path()
    private val pathMeasure = PathMeasure()
    private var hasRenderPath = false
    private var awaitingCommit = false

    init {
        toolOptionsViewController.enable()
        pathToDraw.incReserve(1)
        brushToolOptionsView.setBrushChangedListener(CommonBrushChangedListener(this))
        brushToolOptionsView.setBrushPreviewListener(CommonBrushPreviewListener(toolPaint, toolType))
        brushToolOptionsView.setCurrentPaint(toolPaint.paint)
        brushToolOptionsView.setStrokeCapButtonChecked(toolPaint.strokeCap)
        brushToolOptionsView.setBrushPresetChecked(toolPaint.brushPreset)
    }

    override fun draw(canvas: Canvas) {
        val paint = previewPaint
        synchronized(pathLock) {
            if (!hasRenderPath) return
            renderPathSnapshot.set(pathToDraw)
        }
        canvas.run {
            save()
            clipRect(0, 0, workspace.width, workspace.height)
            if (paint.pathEffect is DashPathEffect) {
                drawDashedPath(this, renderPathSnapshot, paint)
            } else {
                drawPath(renderPathSnapshot, paint)
            }
            restore()
        }
    }

    private fun drawDashedPath(canvas: Canvas, path: Path, basePaint: Paint) {
        dashedPaint.set(basePaint)
        dashedPaint.pathEffect = null
        val w = basePaint.strokeWidth.coerceAtLeast(1f)
        val dash = (w * 1.1f).coerceAtLeast(2f)
        val gap = (w * 1.6f).coerceAtLeast(3f)
        val step = dash + gap
        pathMeasure.setPath(path, false)
        do {
            val len = pathMeasure.length
            var dist = 0f
            while (dist < len) {
                dashSegment.rewind()
                pathMeasure.getSegment(dist, min(dist + dash, len), dashSegment, true)
                canvas.drawPath(dashSegment, dashedPaint)
                dist += step
            }
        } while (pathMeasure.nextContour())
    }

    private fun hideBrushSpecificLayoutOnHandleDown() {
        if (toolOptionsViewController.isVisible) {
            if (brushToolOptionsView.getTopToolOptions().visibility == View.VISIBLE) {
                toolOptionsViewController.slideUp(brushToolOptionsView.getTopToolOptions(), willHide = true, showOptionsView = false)
            }
            if (brushToolOptionsView.getBottomToolOptions().visibility == View.VISIBLE) {
                toolOptionsViewController.slideDown(brushToolOptionsView.getBottomToolOptions(), willHide = true, showOptionsView = false)
            }
        }
    }

    private fun showBrushSpecificLayoutOnHandleUp() {
        if (!toolOptionsViewController.isVisible) {
            if (brushToolOptionsView.getBottomToolOptions().visibility == View.INVISIBLE) {
                toolOptionsViewController.slideDown(brushToolOptionsView.getTopToolOptions(), willHide = false, showOptionsView = true)
            }
            if (brushToolOptionsView.getBottomToolOptions().visibility == View.INVISIBLE) {
                toolOptionsViewController.slideUp(brushToolOptionsView.getBottomToolOptions(), willHide = false, showOptionsView = true)
            }
        }
    }

    override fun handleDown(coordinate: PointF?): Boolean {
        coordinate ?: return false
        super.handleDown(coordinate)
        initialEventCoordinate = PointF(coordinate.x, coordinate.y)
        previousEventCoordinate = PointF(coordinate.x, coordinate.y)
        synchronized(pathLock) {
            if (awaitingCommit) {
                awaitingCommit = false
                pathToDraw.rewind()
            }
            pathToDraw.moveTo(coordinate.x, coordinate.y)
            hasRenderPath = true
        }
        drawToolMovedDistance.set(0f, 0f)
        pointArray.add(PointF(coordinate.x, coordinate.y))
        pathInsideBitmap = workspace.contains(coordinate)
        return true
    }

    override fun handleDownAnimations(coordinate: PointF?) {
        hideBrushSpecificLayoutOnHandleDown()
    }

    override fun handleUpAnimations(coordinate: PointF?) {
        showBrushSpecificLayoutOnHandleUp()
        super.handleUp(coordinate)
    }

    override fun handleMove(coordinate: PointF?, shouldAnimate: Boolean): Boolean {
        if (eventCoordinatesAreNull() || coordinate == null) {
            return false
        }
        super.handleMove(coordinate, shouldAnimate)
        if (shouldAnimate) {
            hideBrushSpecificLayoutOnHandleDown()
        }
        previousEventCoordinate?.let {
            val midX = (it.x + coordinate.x) * 0.5f
            val midY = (it.y + coordinate.y) * 0.5f
            synchronized(pathLock) {
                pathToDraw.quadTo(it.x, it.y, midX, midY)
                pathToDraw.incReserve(1)
                hasRenderPath = true
            }
            drawToolMovedDistance.set(
                drawToolMovedDistance.x + abs(coordinate.x - it.x),
                drawToolMovedDistance.y + abs(coordinate.y - it.y)
            )
            pointArray.add(PointF(coordinate.x, coordinate.y))
            it.set(coordinate.x, coordinate.y)
        }
        if (!pathInsideBitmap && workspace.contains(coordinate)) {
            pathInsideBitmap = true
        }
        return true
    }

    override fun handleUp(coordinate: PointF?): Boolean {
        if (eventCoordinatesAreNull() || coordinate == null) {
            return false
        }
        showBrushSpecificLayoutOnHandleUp()
        super.handleUp(coordinate)

        if (!pathInsideBitmap && workspace.contains(coordinate)) {
            pathInsideBitmap = true
        }

        previousEventCoordinate?.let {
            drawToolMovedDistance.set(
                drawToolMovedDistance.x + abs(coordinate.x - it.x),
                drawToolMovedDistance.y + abs(coordinate.y - it.y)
            )
        }

        return if (MOVE_TOLERANCE < max(drawToolMovedDistance.x, drawToolMovedDistance.y)) {
            addPathCommand(coordinate)
        } else {
            initialEventCoordinate?.let {
                return addPointCommand(it)
            }
            false
        }
    }

    override fun resetInternalState(stateChange: StateChange) {
        if (stateChange == StateChange.MOVE_CANCELED) {
            synchronized(pathLock) { awaitingCommit = false }
        }
        super.resetInternalState(stateChange)
    }

    override fun toolPositionCoordinates(coordinate: PointF): PointF = coordinate

    fun clearCommittedPathPreview() {
        synchronized(pathLock) {
            if (awaitingCommit) {
                awaitingCommit = false
                hasRenderPath = false
                pathToDraw.rewind()
            }
        }
    }

    override fun resetInternalState() {
        synchronized(pathLock) {
            if (!awaitingCommit) {
                hasRenderPath = false
                pathToDraw.rewind()
            }
        }
        pointArray.clear()
        initialEventCoordinate = null
        previousEventCoordinate = null
    }

    override fun changePaintColor(color: Int, invalidate: Boolean) {
        super.changePaintColor(color, invalidate)
        if (invalidate) brushToolOptionsView.invalidate()
    }

    private fun eventCoordinatesAreNull(): Boolean =
        initialEventCoordinate == null || previousEventCoordinate == null

    private fun addPathCommand(coordinate: PointF): Boolean {
        synchronized(pathLock) {
            pathToDraw.lineTo(coordinate.x, coordinate.y)
        }

        if (!pathInsideBitmap) {
            resetInternalState(StateChange.RESET_INTERNAL_STATE)
            return false
        }

        synchronized(pathLock) { if (toolType == ToolType.BRUSH) awaitingCommit = true }
        if (toolType == ToolType.ERASER) {
            val command = commandFactory.createPathCommand(bitmapPaint, pathToDraw)
            commandManager.addCommand(command)
        } else {
            var distance: Double? = null
            initialEventCoordinate?.apply {
                distance = sqrt(((coordinate.x - x) * (coordinate.x - x) + (coordinate.y - y) * (coordinate.y - y)).toDouble())
            }
            val speed = distance?.div(drawTime)

            if (!smoothing || speed != null && speed < threshold) {
                val command = commandFactory.createPathCommand(bitmapPaint, pathToDraw)
                commandManager.addCommand(command)
            } else {
                val pathNew = AdvancedSettingsAlgorithms.smoothingAlgorithm(pointArray)
                val command = commandFactory.createPathCommand(bitmapPaint, pathNew)
                commandManager.addCommand(command)
            }
        }

        pointArray.clear()
        return true
    }

    private fun addPointCommand(coordinate: PointF): Boolean {
        if (!pathInsideBitmap) {
            resetInternalState(StateChange.RESET_INTERNAL_STATE)
            return false
        }

        pointArray.clear()
        synchronized(pathLock) {
            if (toolType == ToolType.BRUSH) {
                awaitingCommit = true
                pathToDraw.moveTo(coordinate.x, coordinate.y)
                pathToDraw.lineTo(coordinate.x + 0.01f, coordinate.y)
                hasRenderPath = true
            }
        }
        val command = commandFactory.createPointCommand(bitmapPaint, coordinate)
        commandManager.addCommand(command)
        return true
    }
}
