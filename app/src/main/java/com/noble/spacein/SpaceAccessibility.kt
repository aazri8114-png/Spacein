package com.noble.spacein

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

class SpaceAccessibility : AccessibilityService() {
    companion object {
        var inst: SpaceAccessibility? = null
        fun tap(x: Float, y: Float): Boolean {
            val s = inst ?: return false
            val p = Path().apply { moveTo(x, y) }
            s.dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 25)).build(), null, null)
            return true
        }
        fun shot(): Boolean = inst?.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) ?: false
    }
    override fun onServiceConnected() { inst = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { inst = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
