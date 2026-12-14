package dev.actionhub

import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import android.os.Build
import android.content.Intent
import kotlinx.coroutines.*

import android.os.*
import android.content.*
import java.util.UUID

@Composable fun MainActivity.ToolsPage(c:Config) {
    when(page) {
        Page.Watch -> {
            var base by remember {mutableLongStateOf(c["base"].toLongOrNull() ?: 0)}
            var start by remember {mutableLongStateOf(c["start"].toLongOrNull() ?: 0)}
            var elapsed by remember {mutableLongStateOf(base)}
            LaunchedEffect(start,base) {
                while(true) { elapsed=base+if(start!=0L) (SystemClock.elapsedRealtime()-start).coerceAtLeast(0) else 0;delay(90) }
            }
            Panel {
                Text(duration(elapsed)+".${elapsed/100%10}",fontSize=44.sp,lineHeight=54.sp)
                Button({
                    if(start!=0L) {base=elapsed;start=0} else start=SystemClock.elapsedRealtime()
                    hub.put("base",base);hub.put("start",start)
                }) {Text(if(start==0L)"Start" else "Pause")}
                TextButton({base=0;start=0;hub.put("base",0);hub.put("start",0)}) {Text("Reset")}
            }
        }
        Page.Shelf,Page.Notes -> {
            val shelf=page==Page.Shelf
            var text by remember {mutableStateOf("")}
            var folder by remember {mutableStateOf("")}
            Panel {
                Field(if(shelf) "Paste or type" else "Write a note",text) {text=it}
                Field("Category",folder) {folder=it}
                if(shelf) TextButton({
                    text=system<ClipboardManager>().primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                    if(text.isEmpty()) tell("No text to paste")
                }) {Text("Paste clipboard text")}
                Button({
                    hub.save(Entry(UUID.randomUUID().toString(),if(shelf) "clip" else "note",
                        text.trim().lineSequence().first().take(44),body=text,folder=folder))
                    text=""
                },enabled=text.isNotBlank()) {Text("Save locally")}
            }
            Listing(if(shelf) setOf("clip","code") else setOf("note"))
        }
        Page.Battery -> {
            var low by remember {mutableIntStateOf(c.number("low",20))}
            var high by remember {mutableIntStateOf(c.number("high",80))}
            var d by remember {mutableStateOf(hub.state())}
            LaunchedEffect(Unit) {while(true){d=hub.state();delay(10000)}}
            Panel {
                Text("${d.percent}%",fontSize=44.sp,lineHeight=50.sp)
                val b=system<BatteryManager>()
                val left=b.computeChargeTimeRemaining()
                Hint(if(d.charging) "Charging"+if(left>0) " • ~${left/60000} min remaining" else "" else "On battery")
                Toggle("Battery reminders","Low, charge target and full. Android schedules checks roughly every 15 minutes or longer. Short transitions may be missed.",c.on("battery")) {
                    if(it) alerts {batterySchedule(true)} else batterySchedule(false)
                }
                Range("Charge reminder",low,5,49,"%") { low=it }
                Range("Charge target",high,50,99,"%") {high=it}
                Button({hub.put("low",low);hub.put("high",high);tell("Thresholds saved")}) {Text("Save alerts")}
                Line("Threshold shortcut",c[Trigger.BATTERY].action.label,click={editor=Trigger.BATTERY})
                Hint("These alerts do not limit charging.")
            }
        }
        Page.Vault -> {
            Hint("Move saved items here from their details. Strong biometrics unlock one item at a time. Restore returns an item to ordinary local storage. Changing enrolled biometrics can make vault files unreadable.")
            val files=remember(revision) {filesDir.listFiles()?.filter {it.extension=="vault"}.orEmpty()}
            if(files.isEmpty()) Panel { Hint("Vault empty") }
            files.sortedByDescending {it.lastModified()}.forEach { f ->
                Panel {
                    Line("Encrypted item",date(f.lastModified()),Icons.Default.Lock,{restore(f)})
                    TextButton({prompt=Prompt("Delete encrypted item?","This cannot be undone.","Delete") {f.delete();revision++}}) {Text("Delete")}
                }
            }
        }
        else -> {
            Panel(tint=colors.primaryContainer) {
                Line("Battery assistant",if(c.on("battery")) "Alerts on" else "Set charging reminders",click={go(Page.Battery)})
                Line("Sound profiles",c.profile,click={go(Page.Profiles)})
                Line("Crop & annotate","Choose a screenshot or photo",click={go(Page.Editor)})
            }
            val groups=listOf(
                "Create" to listOf(Action.NOTE,Action.CLIP,Action.VAULT,Action.RECORD,Action.SCAN,Action.DOCUMENT),
                "Capture" to listOf(Action.CAMERA,Action.SELFIE,Action.LIGHT,Action.SCREENSHOT,Action.DISPLAY),
                "Essentials" to listOf(Action.WATCH,Action.TIMER,Action.CALC,Action.DIAL,Action.ASSIST,Action.DND,Action.SOUND),
                "Media" to listOf(Action.PLAY,Action.NEXT,Action.PREV),
                "Android" to listOf(Action.BATTERY,Action.ALERTS))
            groups.forEach { (name,actions) ->
                Heading(name)
                Panel {
                    actions.forEach { a ->
                        Line(a.label,click={hub.dispatcher.run(a)})
                    }
                }
            }
        }
    }
}
