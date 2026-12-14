package dev.actionhub

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.*
import android.content.*
import android.hardware.camera2.*
import android.media.AudioManager
import android.net.Uri
import android.os.*
import android.provider.*
import android.view.KeyEvent
import androidx.core.app.NotificationCompat

fun Action.requirement() = when(this) {
    Action.LIGHT,Action.CAMERA,Action.SELFIE,Action.SCAN,Action.DOCUMENT -> "Camera access"
    Action.DND,Action.SOUND,Action.PROFILE -> "Policy access for silent or DND"
    Action.RECORD,Action.MARK -> "Visible recorder • microphone and notification access"
    Action.SCREENSHOT -> "Volume service or system shortcut"
    Action.DISPLAY -> "Android screen sharing consent every session"
    Action.STOP,Action.PAUSE -> "Active voice note"
    else -> "No special access • supporting app may be required"
}
class ActionDispatcher(private val h:Hub) {
    private val gate=DispatchGate()
    private val audio get() = h.system<AudioManager>()
    private val policy get() = h.system<NotificationManager>()
    private val cameras get() = h.system<CameraManager>()
    private val torches=mutableMapOf<String,Boolean>()
    private var watching=false
    fun keys():Set<Trigger> {
        val device=h.state()
        return Trigger.entries.filter { it.key && gate.allowed(it,h.c[it],device,SystemClock.elapsedRealtime()) }.toSet()
    }
    fun trigger(t:Trigger) = gate.dispatch(t,h.c[t],h.state(),SystemClock.elapsedRealtime()) { a,arg ->
        // A battery change is not an affirmative microphone interaction.
        if(t==Trigger.BATTERY && (a==Action.RECORD || (a==Action.MARK && !Voice.state.value.active))) ask(a,arg)
        else run(a,arg)
    }

    private fun ask(a:Action,arg:String):Boolean {
        if(!h.canNotify(ALERT)) { h.tell("Open Action Hub to continue"); return false }
        policy.notify(200+a.ordinal,NotificationCompat.Builder(h,ALERT).setSmallIcon(R.drawable.bolt)
            .setContentTitle(a.label).setContentText("Tap to continue in Action Hub")
            .setContentIntent(h.pending(a,arg)).setAutoCancel(true).build())
        return true
    }
    private fun open(a:Action,arg:String):Boolean {
        h.visible?.let { it.accept(a,arg); return true }
        if(h.keys.value!=null && h.c.on("consent") && h.state().let { it.awake && !it.locked }) {
            h.keys.value!!.startActivity(h.route(a,arg))
            return true
        }
        return ask(a,arg)
    }
    fun run(a:Action,arg:String=""):Boolean = try {
        when(a) {
            Action.NONE -> false
            Action.LIGHT -> if(h.granted(Manifest.permission.CAMERA)) torch() else open(a,arg)
            Action.SCREENSHOT -> if(h.c.on("consent") && h.keys.value?.performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)==true) true else {
                h.tell("Use Power + Volume down for a system screenshot"); false
            }
            Action.PLAY,Action.NEXT,Action.PREV -> {
                val code=when(a) { Action.NEXT -> 87; Action.PREV -> 88; else -> 85 }
                for(edge in 0..1) audio.dispatchMediaKeyEvent(KeyEvent(edge,code))
                true
            }
            Action.STOP,Action.PAUSE,Action.MARK -> {
                if(Voice.state.value.active) {
                    h.startService(Intent(h,Voice::class.java).setAction(a.name)); true
                } else if(a==Action.MARK) open(a,arg) else { h.tell("No active recording"); false }
            }
            Action.DND,Action.PROFILE,Action.SOUND -> {
                val p=when(a) {
                    Action.DND -> "Meeting"
                    Action.SOUND -> when(audio.ringerMode) { 2 -> "Vibration"; 1 -> "Silent"; else -> "Normal" }
                    else -> arg
                }
                val mode=h.c["mode$p"].ifBlank {
                    when(p) { "Sleep","Meeting" -> "Focus"; "Vibration","Silent" -> p; else -> "Normal" }
                }
                if((mode in listOf("Focus","Silent") || audio.ringerMode==0) && !policy.isNotificationPolicyAccessGranted)
                    open(Action.PROFILE,p)
                else {
                    if(policy.isNotificationPolicyAccessGranted && (mode=="Focus" || h.c.on("focus")))
                        policy.setInterruptionFilter(if(mode=="Focus") NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                    if(mode!="Focus") audio.ringerMode=when(mode) { "Vibration" -> 1; "Silent" -> 0; else -> 2 }
                    h.put("focus",mode=="Focus"); h.put("profile",p); h.tell("$p profile"); true
                }
            }
            else -> open(a,arg)
        }
    } catch(e:Exception) { h.tell("Unavailable • ${a.label}"); false }

    private fun torch():Boolean {
        val id=cameras.cameraIdList.filter { cameras.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE]==true }
            .sortedByDescending { cameras.getCameraCharacteristics(it)[CameraCharacteristics.LENS_FACING]==CameraCharacteristics.LENS_FACING_BACK }
            .firstOrNull() ?: run { h.tell("No flash unit detected"); return false }
        if(!watching) {
            watching=true
            cameras.registerTorchCallback(object:CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId:String,enabled:Boolean) { torches[cameraId]=enabled }
                override fun onTorchModeUnavailable(cameraId:String) { torches.remove(cameraId) }
            },Handler(Looper.getMainLooper()))
            Handler(Looper.getMainLooper()).postDelayed({ runCatching { switch(id) }.onFailure { h.tell("Flash is busy") } },120)
        } else switch(id)
        return true
    }
    private fun switch(id:String) {
        val next=torches[id]!=true
        cameras.setTorchMode(id,next)
        torches[id]=next
    }
}

fun MainActivity.external(a:Action,arg:String) {
    val i=when(a) {
        Action.CAMERA -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        Action.CALC -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_CALCULATOR)
        Action.WATCH -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
        Action.TIMER -> Intent(AlarmClock.ACTION_SET_TIMER)
        Action.ALERTS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName)
        Action.BATTERY -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
        Action.ASSIST -> Intent(Intent.ACTION_ASSIST)
        Action.APP,Action.MUSIC -> packageManager.getLaunchIntentForPackage(arg)
        Action.WEB,Action.SHORTCUT -> Uri.parse(arg).takeIf { it.scheme=="https" && !it.host.isNullOrBlank() }?.let { Intent(Intent.ACTION_VIEW,it) }
        Action.CONTACT -> Uri.parse(arg).takeIf { it.authority==ContactsContract.AUTHORITY }?.let { Intent(Intent.ACTION_VIEW,it) }
        Action.DIAL -> Intent(Intent.ACTION_DIAL)
        else -> null
    }
    if(i==null || runCatching { startActivity(i) }.isFailure) tell("No compatible app or destination available")
}
