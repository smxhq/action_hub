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

import android.media.MediaPlayer
import android.content.*
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import kotlin.math.*
import androidx.compose.ui.geometry.*

fun MainActivity.share(e:Entry,view:Boolean=false) {
    val i=if(e.type in listOf("voice","video","image")) {
        val uri=FileProvider.getUriForFile(this,"dev.actionhub.files",File(hub.media,e.id))
        val mime=when(e.type) {"voice"->"audio/mp4"; "video"->"video/mp4";else->"image/jpeg"}
        (if(view) Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime)
        else Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,e.body)
    runCatching {startActivity(if(view) i else Intent.createChooser(i,null))}.onFailure {tell("No supporting application")}
}
@Composable fun MainActivity.Recordings() {
    val s by Voice.state.collectAsState()
    val active=s.active
    Panel(tint=colors.primaryContainer) {
        Text(if(!active) "New voice note" else if(s.paused) "Paused" else "Recording",fontWeight=FontWeight.Medium)
        Text(duration(s.ms),fontSize=44.sp,lineHeight=48.sp,letterSpacing=(-1).sp)
        val ink=colors.onPrimaryContainer
        Canvas(Modifier.fillMaxWidth().height(74.dp)) {
            val w=size.width/80
            for(i in 0..79) {
                val h=maxOf(2.dp.toPx(),size.height*sqrt(s.peaks.getOrNull(i-80+s.peaks.size) ?: 0f))
                drawLine(ink,Offset((i+.5f)*w,(size.height-h)/2),Offset((i+.5f)*w,(size.height+h)/2),w*.62f,StrokeCap.Round)
            }
        }
        if(active) {
            Row(horizontalArrangement=gap) {
                Button({hub.dispatcher.run(Action.PAUSE)}) {Text(if(s.paused)"Resume" else "Pause")}
                Button({hub.dispatcher.run(Action.STOP)},colors=ButtonDefaults.buttonColors(containerColor=Color(0xffa43334))) {Text("Stop & save")}
            }
            OutlinedButton({hub.dispatcher.run(Action.MARK)}) {Text("Bookmark  ·  ${s.marks.size}")}
        } else {
            Button({hub.dispatcher.run(Action.RECORD)}) {Icon(painterResource(R.drawable.mic),null);Text("  Start recording")}
            Hint("AAC • local storage. Record only with permission.")
        }
    }
    Heading("Library")
    Listing(setOf("voice","video","image"))
}
@Composable fun MainActivity.Listing(types:Set<String>) {
    val stream=remember {hub.catalog.all()}
    val rows by stream.collectAsState(initial=null)
    var filter by remember {mutableStateOf("")}
    var sort by remember {mutableStateOf("Latest")}
    var folder by remember {mutableStateOf("All")}
    val entries=rows?.filter {it.type in types}
    if(entries==null) {CircularProgressIndicator();return}
    if(entries.isEmpty()) {Panel {Hint("Nothing saved here yet.")};return}
    Field("Search titles, folders and text",filter) {filter=it}
    Choices(listOf("Latest","Title","Favourites"),sort) {sort=it}
    val folders=entries.map {it.folder}.filter(String::isNotBlank).distinct()
    if(folders.isNotEmpty()) Choices(listOf("All")+folders,folder) {folder=it}
    val visible=entries.filter { (sort!="Favourites" || it.star) && (folder=="All" || folder !in folders || it.folder==folder) &&
        (it.title+" "+it.folder+" "+it.body).contains(filter,true) }.let { if(sort=="Title") it.sortedBy {e->e.title.lowercase()} else it }
    if(visible.isEmpty()) Hint("No matches")
    visible.forEach { e ->
        Panel {
            Line(e.title,listOf(e.type,if(e.duration>0) duration(e.duration) else "",e.folder,date(e.created)).filter {it.isNotBlank()}.joinToString(" • "),
                click={selected=e}) { IconButton({hub.save(e.copy(star=!e.star))}) {Icon(Icons.Default.Star,"Favourite",tint=if(e.star) colors.primary else colors.outlineVariant)} }
            if(e.body.isNotBlank()) Text(e.body,maxLines=3,overflow=TextOverflow.Ellipsis)
        }
    }
}

@Composable fun MainActivity.Details(e:Entry) {
    var title by remember {mutableStateOf(e.title)}
    var folder by remember {mutableStateOf(e.folder)}
    var body by remember {mutableStateOf(e.body)}
    if(e.type=="voice") Player(e)
    if(e.type in listOf("video","image")) Button({ share(e,true) }) {Text("Open "+e.type)}
    Panel {
        Hint(date(e.created))
        Field("Title",title) {title=it}
        Field("Folder",folder) {folder=it}
        Field(if(e.type=="voice") "Transcript or notes" else "Text",body) {body=it}
        Row(horizontalArrangement=gap) {
            Button({hub.save(e.copy(title=title,folder=folder,body=body));back()},enabled=title.isNotBlank()) {Text("Save")}
            OutlinedButton({share(e.copy(body=body))}) {Text("Share")}
            if(body.isNotEmpty()) TextButton({system<ClipboardManager>().setPrimaryClip(ClipData.newPlainText(title,body));tell("Copied")}) {Text("Copy")}
        }
        if(e.type=="voice") Transcribe(e) { body=(body+"\n"+it).trim() }
        TextButton({vault(e.copy(title=title,folder=folder,body=body))}) {Text("Move to biometric vault")}
        TextButton({prompt=Prompt("Delete this item?","The local file and its metadata will be removed.","Delete") {
            hub.scope.launch { hub.catalog.remove(e); File(hub.media,e.id).delete(); back() }
        }}) {Text("Delete",color=colors.error)}
    }
}
@Composable fun MainActivity.Player(e:Entry) {
    val player=remember(e.id) {MediaPlayer()}
    var ready by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf(false)}
    var playing by remember {mutableStateOf(false)}
    var time by remember {mutableFloatStateOf(0f)}
    var speed by remember {mutableStateOf("1.0")}
    DisposableEffect(player) {
        runCatching {
            player.setDataSource(File(hub.media,e.id).path)
            player.setOnPreparedListener {ready=true}
            player.setOnCompletionListener {playing=false;time=0f;it.seekTo(0)}
            player.setOnErrorListener { _,_,_-> error=true;playing=false;ready=false;true }
            player.prepareAsync()
        }.onFailure {error=true}
        onDispose { player.release() }
    }
    LaunchedEffect(playing) {while(playing) {time=player.currentPosition.toFloat();delay(200)}}
    Panel {
        Heading(e.title)
        if(error) Hint("Audio unavailable") else if(!ready) CircularProgressIndicator() else {
            Text(duration(time.toLong())+"   /   "+duration(e.duration))
            Slider(time,{time=it;player.seekTo(it.toInt())},valueRange=0f..max(1f,e.duration.toFloat()))
            Button({
                if(playing) player.pause() else player.start()
                playing=player.isPlaying
            }) {Text(if(playing)"Pause" else "Play")}
            Choices(listOf("0.75","1.0","1.25","1.5","2.0"),speed) { n->
                runCatching {
                    player.playbackParams=player.playbackParams.setSpeed(n.toFloat())
                    if(!playing) player.pause()
                    speed=n
                }.onFailure {tell("Playback speed unavailable")}
            }
            e.marks.split(',').mapNotNull {it.toLongOrNull()}.forEach {
                TextButton({player.seekTo(it.toInt());time=it.toFloat()}) {Text("Bookmark   "+duration(it))}
            }
        }
    }
}
