package dev.actionhub

enum class Trigger(val label: String) {
    U("Volume up"), UU("Double up"), UUU("Triple up"), UH("Hold up"),
    D("Volume down"), DD("Double down"), DDD("Triple down"), DH("Hold down"),
    BOTH("Both together"), UD("Up then down"), DU("Down then up"),
    CHOP("Double chop"), TWIST("Wrist twist"), FLIP("Face down"),
    SHAKE("Shake"), PICKUP("Pick up"), BATTERY("Battery threshold"), TILE("Quick tile");
    val key get() = ordinal <= DU.ordinal
    val motion get() = ordinal in CHOP.ordinal..PICKUP.ordinal
    val mark get() = if (this == BOTH) "↑ + ↓" else name.replace("U","↑ ").replace("D","↓ ").replace("H","hold")
}

enum class Action(val label: String, val argument: String = "") {
    NONE("Unassigned"), LIGHT("Flashlight"), CAMERA("Camera"), SELFIE("Selfie camera"),
    SCREENSHOT("Screenshot"), DISPLAY("Record screen"), CALC("Calculator"), SCAN("Scan a code"),
    DOCUMENT("Scan document"), WATCH("Stopwatch"), TIMER("Timer"), NOTE("Quick note"),
    ALERTS("Notification settings"), BATTERY("Battery settings"), SOUND("Cycle sound"),
    DND("Focus • Do Not Disturb"), PROFILE("Activate profile","Profile"), ASSIST("Assistant"),
    APP("Launch app","App"), WEB("Open website","HTTPS address"), CONTACT("Open contact","Contact URI"),
    DIAL("Dialer"), SHORTCUT("App link","HTTPS app link"), MENU("Action menu"),
    PLAY("Play or pause"), NEXT("Next track"), PREV("Previous track"), MUSIC("Music app","App"),
    RECORD("Start recording"), STOP("Stop recording"), PAUSE("Pause or resume"),
    LIBRARY("Recordings"), MARK("Bookmark voice note"), CLIP("Clipboard shelf"), VAULT("Private vault")
}
val profiles = listOf("Normal","Silent","Vibration","Meeting","Sleep","Personal","Custom")
data class Device(val awake:Boolean, val locked:Boolean, val charging:Boolean,
                  val percent:Int, val profile:String, val foreground:String?)
data class Rule(
    val action:Action = Action.NONE, val arg:String = "", val enabled:Boolean = true,
    val screen:Int = 0, val lock:Int = 0, val charge:Int = 0, val min:Int = 0,
    val profile:String = "", val except:Set<String> = emptySet(), val cooldown:Int = 0,
    val sensitivity:Int = 50
) {
    val active get() = enabled && action != Action.NONE
    fun allows(d:Device):Boolean {
        fun matches(filter:Int, value:Boolean) = filter == 0 || (filter == 1) == value
        return active && matches(screen,d.awake) && matches(lock,d.locked) &&
            matches(charge,d.charging) && d.percent >= min &&
            (profile.isEmpty() || profile == d.profile) &&
            (except.isEmpty() || (d.foreground != null && d.foreground !in except))
    }
    fun encode() = listOf(action.name, enabled,screen,lock,charge,min,profile,
        except.joinToString(","),cooldown,sensitivity,arg).joinToString("|")
    companion object {
        fun decode(s:String) = runCatching {
            val p = s.split('|',limit=11)
            Rule(Action.valueOf(p[0]),p[10],p[1].toBooleanStrict(),p[2].toInt(),p[3].toInt(),p[4].toInt(),
                p[5].toInt(),p[6],p[7].split(',').filter(String::isNotBlank).toSet(),
                p[8].toInt(),p[9].toInt())
        }.getOrDefault(Rule())
    }
}

data class Config(val values:Map<String,String> = emptyMap()) {
    operator fun get(k:String) = values[k].orEmpty()
    fun on(k:String) = this[k]=="true"
    fun number(k:String, fallback:Int) = this[k].toIntOrNull() ?: fallback
    val profile get() = this["profile"].ifBlank { "Normal" }
    val gap get() = number("gap",320).coerceIn(150,700)
    val hold get() = number("hold",620).coerceIn(350,1500)
    val rules = Trigger.entries.associateWith {
        values[it.name]?.let(Rule::decode) ?: when(it) {
            Trigger.CHOP -> Rule(Action.LIGHT,enabled=false)
            Trigger.TWIST -> Rule(Action.CAMERA,enabled=false)
            Trigger.FLIP -> Rule(Action.DND,enabled=false)
            Trigger.SHAKE -> Rule(Action.PLAY,enabled=false)
            Trigger.PICKUP -> Rule(Action.MENU,enabled=false)
            Trigger.TILE -> Rule(Action.LIGHT)
            else -> Rule()
        }
    }
    operator fun get(t:Trigger) = rules.getValue(t)
}

/** Single-threaded. Recheck at commitment because lock state may change mid-sequence. */
class DispatchGate {
    private val last = mutableMapOf<Trigger,Long>()
    fun allowed(t:Trigger,r:Rule,d:Device,now:Long) =
        r.allows(d) && (last[t]?.let { now-it >= r.cooldown } ?: true)
    fun dispatch(t:Trigger,r:Rule,d:Device,now:Long,execute:(Action,String)->Boolean):Boolean {
        if (!allowed(t,r,d,now) || !execute(r.action,r.arg)) return false
        last[t]=now
        return true
    }
}
