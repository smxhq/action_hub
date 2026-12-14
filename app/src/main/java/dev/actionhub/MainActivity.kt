package dev.actionhub

import android.Manifest
import android.app.*
import android.content.*
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.provider.MediaStore
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class Page(val label:String) {
    Home("Action Hub"), Buttons("Action Button"), Motion("Gestures"), Tools("Utilities"),
    Library("Recordings"), Settings("Settings"), Permissions("Permission centre"), Setup("Volume shortcuts"),
    Profiles("Sound profiles"), Battery("Battery assistant"), Shelf("Clipboard shelf"), Vault("Private vault"),
    Camera("Camera"), Scan("Scan a code"), Document("Document camera"), Selfie("Selfie camera"),
    Watch("Stopwatch"), Notes("Quick notes"), Editor("Image editor")
}
data class Prompt(val title:String,val text:String,val button:String,val yes:()->Unit)
class RouteActivity:MainActivity()
open class MainActivity:ComponentActivity() {
    var page by mutableStateOf(Page.Home)
    var editor by mutableStateOf<Trigger?>(null)
    var selected by mutableStateOf<Entry?>(null)
    var prompt by mutableStateOf<Prompt?>(null)
    var revision by mutableIntStateOf(0)
    private var pendingPermission:(()->Unit)?=null
    private var initial:Intent?=null
    private var previous=Page.Home
    private val grant=registerForActivityResult(RequestPermission()) { ok ->
        val next=pendingPermission
        pendingPermission=null
        if(ok) next?.invoke() else tell("Access declined • you can change it in Settings")
        revision++
    }
    private val shareScreen=registerForActivityResult(StartActivityForResult()) {
        if(it.resultCode==RESULT_OK && it.data!=null) launchService(Intent(this,DisplayCapture::class.java).putExtra("data",it.data))
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if(savedInstanceState==null) initial=intent else page=Page.valueOf(savedInstanceState.getString("page","Home"))
        setContent {
            val c by hub.config.collectAsState()
            HubTheme(c ?: Config()) {
                Surface {
                    if(c==null) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { CircularProgressIndicator() } else App(c!!)
                    prompt?.let { p ->
                        AlertDialog(onDismissRequest={prompt=null},title={Text(p.title)},text={Text(p.text)},
                            confirmButton={ TextButton({ prompt=null; p.yes() }) { Text(p.button) } },
                            dismissButton={ TextButton({prompt=null}) { Text("Cancel") } })
                    }
                }
            }
        }
    }
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putString("page",page.name); super.onSaveInstanceState(outState)
    }
    override fun onNewIntent(intent:Intent) { super.onNewIntent(intent); initial=intent; handle() }
    override fun onResume() { super.onResume(); hub.visible=this; revision++; handle() }
    override fun onPause() { if(hub.visible===this) hub.visible=null; super.onPause() }
    private fun handle() {
        lifecycleScope.launch {
            hub.config.filterNotNull().first()
            if(hub.visible!==this@MainActivity) return@launch
            val i=initial ?: return@launch
            initial=null
            if(this@MainActivity is RouteActivity) {
                val a=Action.entries.firstOrNull { it.name==i.getStringExtra("action") } ?: return@launch
                val arg=i.getStringExtra("arg").orEmpty()
                if(a==Action.MENU && arg=="tile") {
                    if(!hub.dispatcher.trigger(Trigger.TILE)) tell("Shortcut inactive or conditions unmet")
                } else accept(a,arg)
            } else when(i.action) {
                "dev.actionhub.VOICE" -> go(Page.Library)
                "dev.actionhub.MENU" -> go(Page.Tools)
            }
        }
    }
    fun go(p:Page) {
        previous=if(page.ordinal<=Page.Library.ordinal) page else Page.Home
        page=p; selected=null; editor=null
    }
    fun back() {
        when {
            editor!=null -> editor=null
            selected!=null -> selected=null
            page.ordinal>Page.Library.ordinal -> { page=previous; previous=Page.Home }
            else -> go(Page.Home)
        }
    }
    fun settings(action:String,app:Boolean=false) {
        runCatching { startActivity(Intent(action).apply { if(app) data=Uri.parse("package:$packageName") }) }
            .onFailure { tell("This settings page is unavailable") }
    }
    fun request(permission:String,reason:String,next:()->Unit) {
        if(granted(permission)) next()
        else prompt=Prompt("Allow access?",reason,"Continue") { pendingPermission=next; grant.launch(permission) }
    }
    fun alerts(next:()->Unit) {
        if(Build.VERSION.SDK_INT>=33 && !granted(Manifest.permission.POST_NOTIFICATIONS))
            request(Manifest.permission.POST_NOTIFICATIONS,"Show controls during active sessions, battery alerts and shortcuts that need a tap.") { alerts(next) }
        else if(!canNotify()) prompt=Prompt("Enable notifications","Action Hub needs a visible notification so you can stop active sessions.","Settings") {
            external(Action.ALERTS,"")
        } else next()
    }
    fun launchService(i:Intent) {
        runCatching { startForegroundService(i) }.onFailure { tell("Android blocked this session. Try from the app.") }
    }
    fun accept(a:Action,arg:String="") {
        if(a==Action.CAMERA && !hub.c.on("internalCamera")) {
            val started=runCatching { startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }.isSuccess
            if(started) {
                if(this is RouteActivity) finish()
                return
            }
        }
        when(a) {
            Action.LIGHT,Action.CAMERA,Action.SELFIE,Action.SCAN,Action.DOCUMENT ->
                request(Manifest.permission.CAMERA,"Use the flash unit or camera for photos and local scanning. No images are uploaded.") {
                    if(a==Action.LIGHT) hub.dispatcher.run(a)
                    else go(when(a) { Action.SELFIE -> Page.Selfie; Action.SCAN -> Page.Scan; Action.DOCUMENT -> Page.Document; else -> Page.Camera })
                }
            Action.RECORD,Action.MARK -> {
                go(Page.Library)
                if(!Voice.state.value.active) {
                    fun begin()=alerts {
                        request(Manifest.permission.RECORD_AUDIO,"Record ambient sound into a local voice note. Recording continues with the screen off. Stop from the notification or Recordings.") {
                            launchService(Intent(this,Voice::class.java).setAction("begin").putExtra("mark",a==Action.MARK))
                        }
                    }
                    if(this is RouteActivity) prompt=Prompt("Start a voice note?","The microphone will remain active until stopped. A notification shows recording controls.","Record") { begin() }
                    else begin()
                }
            }
            Action.PROFILE,Action.DND,Action.SOUND -> prompt=Prompt("Do Not Disturb access","Android needs notification policy access to change this sound mode. Grant it, then try the shortcut again.","Open settings") {
                settings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            }
            Action.DISPLAY -> if(DisplayCapture.running.value) stopService(Intent(this,DisplayCapture::class.java)) else alerts {
                shareScreen.launch(system<MediaProjectionManager>().createScreenCaptureIntent())
            }
            Action.MENU -> go(Page.Tools)
            Action.WATCH -> go(Page.Watch)
            Action.LIBRARY -> go(Page.Library)
            Action.NOTE -> go(Page.Notes)
            Action.CLIP -> go(Page.Shelf)
            Action.VAULT -> go(Page.Vault)
            else -> external(a,arg)
        }
    }
}
