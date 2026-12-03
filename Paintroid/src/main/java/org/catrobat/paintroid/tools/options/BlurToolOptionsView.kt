package org.catrobat.paintroid.tools.options

interface BlurToolOptionsView : BrushToolOptionsView {
    fun setCallback(callback: Callback)

    interface Callback {
        fun onStrengthChanged(strength: Int)
    }
}
