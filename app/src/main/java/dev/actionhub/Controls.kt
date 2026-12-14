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

import android.hardware.*
import android.app.NotificationManager
import android.provider.Settings
import android.Manifest
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.*
import androidx.compose.ui.window.Dialog

@Composable fun MainActivity.ButtonsPage(c:Config) {
    val service by hub.keys.collectAsState()
    val observed by hub.observed.collectAsState()
    val active=service!=null && c.on("consent")
    var group by remember { mutableStateOf("Up") }
    var gapMs by remember(c.gap) { mutableIntStateOf(c.gap) }
    var hold by remember(c.hold) { mutableIntStateOf(c.hold) }
    Panel {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=gap) {
            Row(Modifier.clip(round).background(colors.primaryContainer).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.width(43.dp).height(110.dp).background(colors.onPrimaryContainer,RoundedCornerShape(9.dp)),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.SpaceEvenly) {
                    listOf("+","−").forEachIndexed { i,s ->
                        TextButton({group=if(i==0)"Up" else "Down"},contentPadding=PaddingValues(0.dp)) {
                            Text(s,color=colors.primaryContainer,fontSize=22.sp)
                        }
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(if(active) "Listening" else "Service off",fontWeight=FontWeight.SemiBold,fontSize=20.sp)
                Hint(if(active) observed else "Configure now and enable when ready.")
                TextButton({go(Page.Setup)}) { Text(if(active) "Manage access" else "Set up service") }
            }
        }
        Choices(listOf("Normal","Custom"),if(c.on("custom")) "Custom" else "Normal") { hub.put("custom",it=="Custom") }
        Hint(if(c.on("custom")) "Matched presses replace volume. Misses adjust the active stream after the timing window." else "Android changes volume even when a shortcut fires.")
    }
    Choices(listOf("Up","Down","Together"),group) { group=it }
    Panel {
        Trigger.entries.filter { it.key && when(group) {
            "Up" -> it.ordinal<4
            "Down" -> it.ordinal in 4..7
            else -> it.ordinal>=8
        } }.forEach { t ->
            val r=c[t]
            Line(t.mark+"  ·  "+t.label,if(r.active) r.action.label else if(r.action!=Action.NONE) "Disabled" else "Assign action",click={editor=t})
        }
    }
    Panel {
        Heading("Timing")
        Range("Between presses",gapMs,150,700," ms") {gapMs=it}
        Range("Hold",hold,350,1500," ms") {hold=it}
        if(gapMs!=c.gap || hold!=c.hold) Button({hub.put("gap",gapMs);hub.put("hold",hold)}) {Text("Apply timing")}
        Hint("Both keys must overlap within 140 ms. A longer matching sequence takes priority. Android may reserve both buttons for accessibility.")
    }
}
@Composable fun MainActivity.MotionPage(c:Config) {
    val running by MotionService.running.collectAsState()
    val status by MotionService.feedback.collectAsState()
    val sensors=system<SensorManager>()
    var testing by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { MotionService.test=null } }
    Panel(tint=colors.primaryContainer) {
        Heading(if(running) "Listening" else "Motion is off")
        Hint("Experimental • a visible session uses battery. Sleeping phones can miss gestures.")
        Button({
            if(running) stopService(Intent(this@MotionPage,MotionService::class.java))
            else alerts { launchService(Intent(this@MotionPage,MotionService::class.java)) }
        }) { Text(if(running) "Stop listening" else "Start listening") }
        if(running) {
            Toggle("Test without actions",status,testing) { testing=it;MotionService.test=if(it) Trigger.SHAKE else null }
        }
        if(sensors.getDefaultSensor(Sensor.TYPE_PROXIMITY)!=null)
            Toggle("Pocket guard","Can suppress face-down gestures",!c.on("ignorePocket")) { hub.put("ignorePocket",!it) }
        else Hint("No proximity sensor • pocket guard unavailable")
    }
    Trigger.entries.filter { it.motion }.forEach { t ->
        val r=c[t]
        val supported=sensors.getDefaultSensor(t.sensor())!=null
        Panel {
            Line(t.label,when(t) {
                Trigger.CHOP -> "Two sharp vertical strokes"
                Trigger.TWIST -> "Turn your wrist out and back"
                Trigger.FLIP -> "Rest face down for a moment"
                Trigger.PICKUP -> "Lift and tilt after two seconds flat"
                else -> "Shake side to side three times"
            },click={editor=t}) {
                Switch(r.active,{ hub.put(t.name,r.copy(enabled=it).encode()) },enabled=supported && r.action!=Action.NONE)
            }
            Line(if(supported) r.action.label else "Required sensor missing","Sensitivity • ${r.sensitivity}%",click={editor=t})
        }
    }
    Hint("Global back taps and three-finger swipes are unavailable. Try a volume shortcut for screenshots.")
}

@Composable fun MainActivity.Pick(title:String,value:String,list:List<Pair<String,String>>,set:(String)->Unit) {
    var choosing by remember {mutableStateOf(false)}
    Line(title,list.firstOrNull {it.first==value}?.second ?: value.ifEmpty {"Choose"},click={choosing=true})
    if(choosing) Dialog({choosing=false}) {
        var find by remember {mutableStateOf("")}
        Panel(Modifier.fillMaxHeight(.83f)) {
            Heading(title)
            Field("Search",find) {find=it}
            LazyColumn(Modifier.weight(1f)) {
                items(list.filter {it.second.contains(find,true)}) { (k,name) ->
                    Line(name,if(k==value)"Selected" else "",click={set(k);choosing=false})
                }
            }
            TextButton({choosing=false}) {Text("Cancel")}
        }
    }
}
@Composable fun MainActivity.EditRule(c:Config,t:Trigger) {
    var r by remember(t) {mutableStateOf(c[t])}
    var apps by remember {mutableStateOf(emptyList<Pair<String,String>>())}
    val contact=rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri->
        if(uri!=null) r=r.copy(arg=uri.toString())
    }
    val observed by hub.observed.collectAsState()
    val motion by MotionService.feedback.collectAsState()
    val showApps=r.action.argument=="App" || c.on("packages")
    LaunchedEffect(showApps) {
        if(showApps) apps=withContext(Dispatchers.IO) {
            packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
                .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }.distinctBy {it.first}.sortedBy {it.second.lowercase()}
        }
    }
    Panel {
        Pick("Action",r.action.name,Action.entries.map { it.name to it.label }) {
            r=r.copy(action=Action.valueOf(it),enabled=it!="NONE",arg="")
        }
        when(r.action.argument) {
            "App" -> Pick("Application",r.arg,apps) {r=r.copy(arg=it)}
            "Profile" -> Pick("Profile",r.arg,profiles.map { it to it }) {r=r.copy(arg=it)}
            "Contact URI" -> OutlinedButton({runCatching { contact.launch(null) }.onFailure {tell("Contacts unavailable")} }) {Text(if(r.arg.isBlank()) "Choose contact" else "Change contact")}
            "" -> Unit
            else -> Field(r.action.argument,r.arg) {r=r.copy(arg=it.trim())}
        }
        if(r.action!=Action.NONE) {
            Hint(if(r.action==Action.CAMERA && !c.on("internalCamera")) "Opens the system camera when available" else r.action.requirement())
            Toggle("Enabled",value=r.enabled) { r=r.copy(enabled=it) }
        }
        if(t.motion) Range("Sensitivity",r.sensitivity,0,100,"%") {r=r.copy(sensitivity=it)}
        if(t.key) {
            if(c.rules.keys.any { it.key && it!=t && c[it].active && (it.name.startsWith(t.name) || t.name.startsWith(it.name)) })
                Hint("Shares presses with another shortcut. Shorter matches wait for a release or timeout.")
            Hint(observed)
        }
        if(t.motion) Hint(motion)
        val valid=when(r.action.argument) {
            "" -> true
            "HTTPS address","HTTPS app link" -> r.arg.startsWith("https://") && !android.net.Uri.parse(r.arg).host.isNullOrBlank()
            else -> r.arg.isNotBlank()
        }
        Row(horizontalArrangement=gap) {
            Button({ hub.put(t.name,r.encode()) {editor=null} },enabled=valid) { Text("Save") }
            OutlinedButton({ hub.dispatcher.run(r.action,r.arg) },enabled=valid && r.action!=Action.NONE) {Text("Test action")}
        }
        Hint("Test action ignores conditions. Save, then try the actual trigger to check the full rule.")
    }
    Panel {
        Heading("Only when")
        listOf(listOf("Any screen","On","Off"),listOf("Any lock","Locked","Unlocked"),listOf("Any power","Charging","Unplugged")).forEachIndexed { i,items ->
            Choices(items,items[listOf(r.screen,r.lock,r.charge)[i]]) {
                val n=items.indexOf(it)
                r=when(i) {0->r.copy(screen=n);1->r.copy(lock=n);else->r.copy(charge=n)}
            }
        }
        Range("Minimum battery",r.min,0,100,"%") {r=r.copy(min=it)}
        Range("Cooldown",r.cooldown/1000,0,60," s") {r=r.copy(cooldown=it*1000)}
        Pick("Profile",r.profile,listOf("" to "All profiles")+profiles.map {it to it}) {r=r.copy(profile=it)}
        if(c.on("packages")) Pick("Exclude another app","",apps) {r=r.copy(except=r.except+it)}
        else Hint("For app exclusions, enable package detection in the permission centre.")
        r.except.forEach { id -> TextButton({r=r.copy(except=r.except-id)}) {Text("Remove $id")} }
    }
}
@Composable fun MainActivity.SettingsPage(c:Config,refresh:Int) {
    val service by hub.keys.collectAsState()
    when(page) {
        Page.Setup -> {
            Panel {
                Heading("1   Understand key access")
                Text("Android’s Accessibility service can receive hardware key events in other apps. Action Hub checks only Volume Up and Down to run your rules. Other keys are ignored. Custom mode can replace volume changes.")
                Text("No screen content is requested. Key events are never saved or shared. Optional exclusions use the most recent app package in memory. You can decline and still use tiles and in-app actions.")
                Heading("2   Enable in Settings")
                Hint("Choose Action Hub volume shortcuts under downloaded apps and enable Use service. Return here and press a volume key.")
                Button({ hub.put("consent",true) {settings(Settings.ACTION_ACCESSIBILITY_SETTINGS)} }) {Text("I agree • open Settings")}
                TextButton({
                    service?.disableSelf();hub.put("consent",false);hub.put("packages",false);back()
                }) {Text(if(c.on("consent")) "Disconnect and withdraw consent" else "No thanks")}
            }
            Panel {
                Heading("3   Verify")
                val observed by hub.observed.collectAsState()
                Hint(if(service!=null && c.on("consent")) observed else "Waiting for access")
                Hint("Another accessibility key filter or the phone manufacturer can prevent delivery. If no key appears, check your other services or use a tile.")
                Button({go(Page.Buttons)}) {Text("Configure buttons")}
            }
        }
        Page.Permissions -> key(refresh) {
            Panel {
                Line("Volume shortcuts",if(service!=null && c.on("consent")) "Connected" else "Off",click={go(Page.Setup)})
                if(c.on("consent")) Toggle("App exclusions","Use the last window package name in memory. No window text is requested. Rules with exclusions wait for a known app.",c.on("packages")) { hub.put("packages",it) }
                listOf("Microphone" to Manifest.permission.RECORD_AUDIO,"Camera and flashlight" to Manifest.permission.CAMERA).forEach { (title,p) ->
                    Line(title,if(granted(p)) "Allowed • manage in Settings" else "Requested when you use this feature",click={settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,true)})
                }
                Line("Notifications",if(canNotify()) "Session controls enabled" else "Needed for session controls",click={external(Action.ALERTS,"")})
                val access=system<NotificationManager>().isNotificationPolicyAccessGranted
                Line("Do Not Disturb",if(access) "Allowed" else "Needed for focus and silent modes",click={settings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)})
                Hint("Screen capture uses Android consent every time. Vault access requires strong biometrics. No background clipboard or notification reading.")
            }
        }
        Page.Profiles -> {
            Hint("Tap a profile to apply it. Tap its sound setting to customize it. Focus requests priority interruptions. Other Android rules can remain active.")
            profiles.forEach { p ->
                val mode=c["mode$p"].ifBlank {when(p) {"Meeting","Sleep" -> "Focus";"Vibration","Silent" -> p; else -> "Normal"}}
                Panel {
                    Line(p,if(c.profile==p) "Selected" else "Apply profile",click={hub.dispatcher.run(Action.PROFILE,p)})
                    Choices(listOf("Normal","Silent","Vibration","Focus"),mode) {hub.put("mode$p",it)}
                }
            }
        }
        else -> {
            Panel {
                Line("Permission centre","Review or revoke access",Icons.Default.Lock,{go(Page.Permissions)})
                Line("Sound profiles",c.profile,Icons.Default.Person,{go(Page.Profiles)})
                Toggle("Built-in rear camera","Use CameraX for the camera shortcut. Otherwise Android chooses its camera app and initial lens.",c.on("internalCamera")) {hub.put("internalCamera",it)}
                Heading("Appearance")
                Choices(listOf("System","Light","Dark"),c["theme"].ifBlank {"System"}) {hub.put("theme",it)}
                if(Build.VERSION.SDK_INT>=31) Toggle("Wallpaper colours",value=c.on("dynamic")) {hub.put("dynamic",it)}
            }
            Panel {
                Heading("Quick Settings")
                Line("Hub action",c[Trigger.TILE].action.label,click={editor=Trigger.TILE})
                OutlinedButton({addTile(false)}) {Text("Add action tile")}
                OutlinedButton({addTile(true)}) {Text("Add voice tile")}
            }
            Panel {
                Heading("Privacy")
                Hint("Everything stays in app storage unless you share or open content in another app. Voice notes, captures, clips and settings are private to the app but unencrypted outside the vault. Uninstalling removes them. No analytics, internet permission or cloud backup.")
                Hint("Only start recordings where permitted. Session controls are visible in notifications. Android controls system privacy indicators.")
            }
        }
    }
}
