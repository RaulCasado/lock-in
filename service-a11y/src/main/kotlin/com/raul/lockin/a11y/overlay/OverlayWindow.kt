package com.raul.lockin.a11y.overlay

import android.content.Context
import android.view.View
import android.view.WindowManager
import javax.inject.Inject

/** Thin boundary over WindowManager so BadToken recovery can be tested. */
interface OverlayWindow {
    fun addView(view: View, params: WindowManager.LayoutParams)
    fun removeViewImmediate(view: View)
}

interface OverlayWindowFactory {
    fun create(context: Context): OverlayWindow
}

class AndroidOverlayWindowFactory @Inject constructor() : OverlayWindowFactory {
    override fun create(context: Context): OverlayWindow {
        val manager = context.getSystemService(WindowManager::class.java)
            ?: error("WindowManager unavailable")
        return AndroidOverlayWindow(manager)
    }
}

private class AndroidOverlayWindow(private val manager: WindowManager) : OverlayWindow {
    override fun addView(view: View, params: WindowManager.LayoutParams) {
        manager.addView(view, params)
    }

    override fun removeViewImmediate(view: View) {
        manager.removeViewImmediate(view)
    }
}
