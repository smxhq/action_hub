package dev.actionhub

import android.app.*
import android.app.job.*
import android.content.*
import android.graphics.drawable.Icon
import android.os.*
import android.service.quicksettings.*
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

abstract class HubTile:TileService() {
    abstract val record:Boolean
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state=if(record && Voice.state.value.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            subtitle=if(record) (if(Voice.state.value.active) "Stop & save" else "Recorder") else hub.c[Trigger.TILE].action.label
            updateTile()
        }
    }
    // The PendingIntent overload only exists on Android 14 and later.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun openFromTile(action: Action, arg: String) {
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(pending(action, arg))
        else startActivityAndCollapse(route(action, arg))
    }

    override fun onClick() {
        super.onClick()
        unlockAndRun {
            hub.scope.launch {
                val c=hub.config.filterNotNull().first()
                if(record && Voice.state.value.active) hub.dispatcher.run(Action.STOP)
                else if(!record && c[Trigger.TILE].action in listOf(Action.LIGHT,Action.PLAY,Action.NEXT,Action.PREV) &&
                    (c[Trigger.TILE].action!=Action.LIGHT || granted(android.Manifest.permission.CAMERA))) {
                    if(!hub.dispatcher.trigger(Trigger.TILE)) tell("Check action conditions")
                } else {
                    val a=if(record) Action.RECORD else Action.MENU
                    val arg=if(record) "" else "tile"
                    openFromTile(a, arg)
                }
                onStartListening()
            }
        }
    }
}
class RecordTile:HubTile() { override val record=true }
class ActionTile:HubTile() { override val record=false }
fun MainActivity.addTile(record:Boolean) {
    if(Build.VERSION.SDK_INT<33) { tell("Swipe down twice, tap Edit and drag the tile into place"); return }
    val type=if(record) RecordTile::class.java else ActionTile::class.java
    system<StatusBarManager>().requestAddTileService(ComponentName(this,type),
        if(record) "Voice note" else "Hub action",Icon.createWithResource(this,if(record) R.drawable.mic else R.drawable.bolt),
        mainExecutor) { tell(when(it) { 2 -> "Tile added"; 1 -> "Tile already added"; else -> "Use Edit in Quick Settings to add manually" }) }
}

fun Context.batterySchedule(enable:Boolean) {
    val j=system<JobScheduler>()
    if(!enable) j.cancel(70) else {
        val result=j.schedule(JobInfo.Builder(70,ComponentName(this,BatteryJob::class.java))
            .setPeriodic(900000).setPersisted(true).build())
        if(result!=JobScheduler.RESULT_SUCCESS) { tell("Could not schedule checks"); return }
    }
    hub.put("battery",enable)
}
class BatteryJob:JobService() {
    private var task:Job?=null
    override fun onStartJob(params:JobParameters):Boolean {
        task=hub.scope.launch {
            yield()
            val c=hub.config.filterNotNull().first()
            val d=hub.state()
            val reason=when {
                d.percent==100 && d.charging -> "Fully charged"
                d.percent<=c.number("low",20) && !d.charging -> "Time to charge"
                d.percent>=c.number("high",80) && d.charging -> "Charge target reached"
                else -> ""
            }
            if(c.on("battery") && reason.isNotEmpty() && c["lastAlert"]!=reason && canNotify(ALERT)) {
                system<NotificationManager>().notify(71,NotificationCompat.Builder(this@BatteryJob,ALERT)
                    .setContentTitle("$reason • ${d.percent}%").setSmallIcon(R.drawable.bolt)
                    .setContentIntent(pending(Action.BATTERY)).setAutoCancel(true).build())
                hub.dispatcher.trigger(Trigger.BATTERY)
            }
            hub.put("lastAlert",reason) { jobFinished(params,false) }
        }
        return true
    }
    override fun onStopJob(p:JobParameters):Boolean { task?.cancel(); return true }
}

class QuickWidget:android.appwidget.AppWidgetProvider() {
    override fun onUpdate(context:Context,manager:android.appwidget.AppWidgetManager,ids:IntArray) {
        val buttons=android.widget.RemoteViews(context.packageName,R.layout.widget).apply {
            setOnClickPendingIntent(R.id.shortcut,context.pending(Action.MENU,"tile"))
            setOnClickPendingIntent(R.id.voice,context.pending(Action.RECORD))
        }
        ids.forEach {manager.updateAppWidget(it,buttons)}
    }
}
