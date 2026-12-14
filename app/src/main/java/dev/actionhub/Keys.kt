package dev.actionhub

import android.accessibilityservice.*
import android.media.AudioManager
import android.os.*
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class Keys:AccessibilityService() {
    private val clock=Handler(Looper.getMainLooper())
    private val buttons=Buttons({ t ->
        hub.observed.value="Recognized • "+t.label
        hub.dispatcher.trigger(t)
    }, { step ->
        runCatching { system<AudioManager>().adjustVolume(step,AudioManager.FLAG_SHOW_UI) }
            .onFailure { tell("Android blocked volume adjustment") }
    })
    private val timer=object:Runnable {
        override fun run() { buttons.tick(SystemClock.uptimeMillis()); schedule() }
    }
    private fun schedule() {
        clock.removeCallbacks(timer)
        if(buttons.deadline!=Long.MAX_VALUE) clock.postAtTime(timer,buttons.deadline)
    }
    override fun onServiceConnected() { hub.keys.value=this; refresh() }
    fun refresh() {
        val info=serviceInfo ?: return
        val active=hub.c.on("consent")
        val exclusions=active && hub.c.on("packages")
        info.flags=if(active) AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS else 0
        info.eventTypes=if(exclusions) AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED else 0
        serviceInfo=info
        if(!exclusions) hub.foreground=null
        if(!active) onInterrupt()
    }
    override fun onAccessibilityEvent(e:AccessibilityEvent?) {
        if(hub.c.on("packages") && e?.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            hub.foreground=e.packageName?.toString()
    }
    public override fun onKeyEvent(e:KeyEvent):Boolean {
        val k=when(e.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> 'U'
            KeyEvent.KEYCODE_VOLUME_DOWN -> 'D'
            else -> return false
        }
        val c=hub.c
        if(!c.on("consent")) return false
        val owns=when(e.action) {
            KeyEvent.ACTION_DOWN -> {
                if(e.repeatCount==0) hub.observed.value=if(k=='U') "Received • Volume up" else "Received • Volume down"
                val audio=system<AudioManager>()
                if(e.repeatCount==0 && audio.mode!=AudioManager.MODE_NORMAL) return false
                val options=if(e.repeatCount==0) hub.dispatcher.keys() else emptySet()
                buttons.down(k,e.eventTime,c,options,e.repeatCount>0)
            }
            KeyEvent.ACTION_UP -> buttons.up(k,e.eventTime,e.isCanceled)
            else -> false
        }
        schedule()
        return owns
    }
    override fun onInterrupt() { buttons.reset(); clock.removeCallbacks(timer) }
    override fun onDestroy() {
        onInterrupt()
        hub.keys.value=null
        hub.foreground=null
        super.onDestroy()
    }
}
