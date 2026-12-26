package com.temzit.quran.oldui

/** Prevents a listening loop from being restarted while the Activity is stopped. */
internal class RecognitionSessionGate {
    private var foreground = true
    private var active = false

    fun start(): Boolean {
        if (!foreground) return false
        active = true
        return true
    }

    fun stop() { active = false }

    /** Returns whether an active session had to be interrupted. */
    fun onBackground(): Boolean {
        foreground = false
        val wasActive = active
        active = false
        return wasActive
    }

    fun onForeground() { foreground = true }

    fun shouldContinue(): Boolean = foreground && active
}
