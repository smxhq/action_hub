package dev.actionhub

import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import kotlin.math.*

val colors @Composable get()=MaterialTheme.colorScheme
val round=RoundedCornerShape(24.dp)
val gap=Arrangement.spacedBy(12.dp)
@Composable fun HubTheme(c:Config,content:@Composable ()->Unit) {
    val dark=when(c["theme"]) { "Light"->false; "Dark"->true; else->isSystemInDarkTheme() }
    val ctx=LocalContext.current
    val scheme=when {
        c.on("dynamic") && Build.VERSION.SDK_INT>=31 -> if(dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(primary=Color(0xff99e9be),onPrimary=Color(0xff093c2c),
            background=Color(0xff0e1816),surface=Color(0xff182421),surfaceContainer=Color(0xff182421),
            onSurface=Color(0xffe4f3ec),onSurfaceVariant=Color(0xffb3c6bd),primaryContainer=Color(0xff224b3d),
            onPrimaryContainer=Color(0xffbdf6d3),secondaryContainer=Color(0xff393856),onSecondaryContainer=Color(0xffe6e1ff))
        else -> lightColorScheme(primary=Color(0xff146149),onPrimary=Color.White,background=Color(0xfff2f5f1),
            surface=Color.White,surfaceContainer=Color.White,onSurface=Color(0xff142620),
            onSurfaceVariant=Color(0xff53675f),primaryContainer=Color(0xffc6f3d9),onPrimaryContainer=Color(0xff114635),
            secondaryContainer=Color(0xffe5e1ff),onSecondaryContainer=Color(0xff44396f))
    }
    MaterialTheme(colorScheme=scheme,content=content)
}
@Composable fun Panel(modifier:Modifier=Modifier,tint:Color=colors.surface,body:@Composable ColumnScope.()->Unit) {
    Column(modifier.fillMaxWidth().clip(round).background(tint).padding(18.dp),Arrangement.spacedBy(10.dp),content=body)
}
@Composable fun Heading(s:String) = Text(s,fontSize=19.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(top=6.dp))
@Composable fun Hint(s:String) = Text(s,fontSize=14.sp,lineHeight=20.sp,color=colors.onSurfaceVariant)
@Composable fun Line(name:String,detail:String="",icon:ImageVector?=null,click:(()->Unit)?=null,end:@Composable (()->Unit)?=null) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if(click!=null) Modifier.clickable(onClick=click) else Modifier)
        .heightIn(min=52.dp).padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=gap) {
        if(icon!=null) Box(Modifier.size(42.dp).background(colors.primaryContainer,CircleShape),Alignment.Center) {
            Icon(icon,null,tint=colors.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(name,fontSize=16.sp,fontWeight=FontWeight.Medium)
            if(detail.isNotEmpty()) Hint(detail)
        }
        if(end!=null) end() else if(click!=null) Text("›",fontSize=24.sp,color=colors.primary)
    }
}
@Composable fun Toggle(name:String,detail:String="",value:Boolean,update:(Boolean)->Unit) =
    Line(name,detail,click={update(!value)}) { Switch(value,null) }
@Composable fun Choices(list:List<String>,chosen:String,change:(String)->Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),Arrangement.spacedBy(8.dp)) {
        list.forEach { FilterChip(it==chosen,{change(it)},{Text(it)}) }
    }
}
@Composable fun Field(name:String,s:String,update:(String)->Unit) =
    OutlinedTextField(s,update,Modifier.fillMaxWidth(),label={Text(name)},shape=RoundedCornerShape(16.dp))
@Composable fun Range(label:String,current:Int,from:Int,to:Int,unit:String="",change:(Int)->Unit) {
    Text("$label   ·   $current$unit",fontWeight=FontWeight.Medium)
    Slider(current.toFloat(),{change(it.roundToInt())},valueRange=from.toFloat()..to.toFloat())
}
@Composable fun MainActivity.App(c:Config) {
    val tabs=listOf("Home","Buttons","Motion","Tools","Audio")
    val icons=listOf(Icons.Default.Home,Icons.Default.AddCircle,Icons.Default.Refresh,Icons.Default.Build,Icons.Default.PlayArrow)
    val t=editor
    val sub=t!=null || selected!=null || page.ordinal>4
    val now=page
    val voice by Voice.state.collectAsState()
    val display by DisplayCapture.running.collectAsState()
    BackHandler(sub || page!=Page.Home) { back() }
    Scaffold(containerColor=colors.background,contentColor=colors.onSurface,
        bottomBar={
            Column {
                if(display) Button({ stopService(Intent(this@App,DisplayCapture::class.java)) },Modifier.fillMaxWidth()) { Text("Stop screen recording") }
                if(voice.active && page!=Page.Library) Button({go(Page.Library)},Modifier.fillMaxWidth()) { Text("●  Voice note   "+duration(voice.ms)+"    View controls") }
                if(!sub) NavigationBar(containerColor=colors.surface,tonalElevation=0.dp) {
                    tabs.forEachIndexed { i,name ->
                        NavigationBarItem(now.ordinal==i,{ go(Page.entries[i]) },{ Icon(icons[i],null) },
                            label={Text(name,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=11.sp)})
                    }
                }
            }
        }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets).imePadding(),contentAlignment=Alignment.TopCenter) {
            key(now,t,selected?.id) {
                Column(Modifier.widthIn(max=680.dp).fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal=18.dp,vertical=12.dp),gap) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        if(sub) IconButton({back()}) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back") }
                        Text(t?.label ?: if(selected!=null) "Details" else now.label,
                            Modifier.weight(1f),fontWeight=FontWeight.SemiBold,letterSpacing=(-.9).sp,
                            fontSize=if(sub) 25.sp else 31.sp,lineHeight=36.sp)
                        if(!sub) FilledTonalIconButton({go(Page.Settings)}) { Icon(Icons.Default.Settings,"Settings") }
                    }
                    when {
                        t!=null -> EditRule(c,t)
                        selected!=null -> Details(selected!!)
                        else -> when(now) {
                            Page.Home -> Home(c)
                            Page.Buttons -> ButtonsPage(c)
                            Page.Motion -> MotionPage(c)
                            Page.Library -> Recordings()
                            Page.Settings,Page.Setup,Page.Permissions,Page.Profiles -> SettingsPage(c,revision)
                            Page.Camera,Page.Selfie,Page.Document,Page.Scan -> CameraPage(now)
                            Page.Editor -> ImageEditor()
                            else -> ToolsPage(c)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}
@Composable fun MainActivity.Home(c:Config) {
    val keys by hub.keys.collectAsState()
    val motion by MotionService.running.collectAsState()
    val voice by Voice.state.collectAsState()
    val active=keys!=null && c.on("consent")
    var battery by remember { mutableStateOf(hub.state()) }
    LaunchedEffect(revision) { while(true) { battery=hub.state(); delay(30000) } }
    val shortcuts=c.rules.count { it.key.key && it.value.active }
    val gestures=c.rules.count { it.key.motion && it.value.active }
    Box(Modifier.fillMaxWidth().clip(round).background(Color(0xff103f33)).clickable { go(Page.Profiles) }) {
        Canvas(Modifier.align(Alignment.CenterEnd).width(145.dp).height(166.dp)) {
            val center=Offset(size.width*.54f,size.height*.5f)
            for(i in 0..4) drawCircle(Color(0xff77e7af).copy(alpha=.22f),size.width*(.26f+i*.11f),center,style=Stroke(1.2.dp.toPx()))
            rotate(-18f,center) {
                for(i in -2..2) {
                    val length=size.height*listOf(.18f,.33f,.54f,.36f,.19f)[i+2]
                    val width=11.dp.toPx()
                    drawRoundRect(if(i==0) Color.White else Color(0xff92f1bb),
                        Offset(center.x+i*width*1.6f-width/2,center.y-length/2),Size(width,length),CornerRadius(width))
                }
            }
        }
        Column(Modifier.padding(22.dp).fillMaxWidth(.65f),Arrangement.spacedBy(8.dp)) {
            Text("CURRENT PROFILE",fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=1.4.sp,color=Color(0xffa5e9c4))
            Text(c.profile+" ›",color=Color.White,fontSize=30.sp,lineHeight=35.sp,fontWeight=FontWeight.Medium)
            Text("${battery.percent}%  ·  "+if(battery.charging) "Charging" else "On battery",fontSize=14.sp,color=Color.White)
        }
    }
    Heading("Quick actions")
    Row(Modifier.fillMaxWidth(),Arrangement.spacedBy(9.dp)) {
        listOf(Action.RECORD,Action.LIGHT,Action.CAMERA).forEachIndexed { i,a ->
            val bg=listOf(Color(0xffffdbd3),Color(0xffc6f3d9),Color(0xffe5e1ff))[i]
            Column(Modifier.weight(1f).clip(round).background(bg).clickable {
                if(a==Action.RECORD && voice.active) go(Page.Library) else hub.dispatcher.run(a)
            }.padding(vertical=19.dp),Arrangement.spacedBy(9.dp),Alignment.CenterHorizontally) {
                val ink=Color(0xff23362f)
                if(i==2) Icon(painterResource(R.drawable.camera),null,tint=ink) else Icon(painterResource(if(i==0) R.drawable.mic else R.drawable.bolt),null,tint=ink)
                Text(if(i==0) (if(voice.active) "Live" else "Record") else a.label,color=ink,fontWeight=FontWeight.Medium,fontSize=14.sp)
            }
        }
    }
    Heading("Your shortcuts")
    Panel {
        Line("Action Button","$shortcuts assigned  ·  "+if(active) "Connected" else "Off",Icons.Default.AddCircle,{go(Page.Buttons)})
        HorizontalDivider(color=colors.background)
        Line("Gestures","$gestures enabled  ·  "+if(motion) "Listening" else "Stopped",Icons.Default.Refresh,{go(Page.Motion)})
    }
    Panel(tint=colors.primaryContainer) {
        Line(if(active) "Permission centre" else "Set up volume buttons",
            if(active) "Review optional access" else "Enable shortcuts in Android Settings",click={go(if(active) Page.Permissions else Page.Setup)})
    }
}
