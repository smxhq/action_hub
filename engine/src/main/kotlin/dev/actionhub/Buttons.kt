package dev.actionhub

/** All times use uptimeMillis. Only down edges choose ownership. Repeats and releases inherit it. */
class Buttons(private val dispatch:(Trigger)->Boolean, private val volume:(Int)->Unit) {
    private data class Press(val key:Char,val time:Long,val consume:Boolean,var done:Boolean=false,var repeating:Boolean=false)
    private val held = mutableMapOf<Char,Press>()
    private val taps = mutableListOf<Press>()
    private var expires = Long.MAX_VALUE
    private var targets = emptySet<Trigger>()
    private var holdMs = 620
    private var interval = 320
    private fun token() = taps.joinToString("") { it.key.toString() }
    private fun longer(prefix:String) = targets.any { it.name.startsWith(prefix) &&
        it.name.length > prefix.length && !it.name.endsWith("H") }
    private fun Press.adjust() { if (consume) volume(if (key=='U') 1 else -1) }
    private fun commit() {
        while (taps.isNotEmpty()) {
            val s=token()
            val match=targets.filter { s.startsWith(it.name) }.maxByOrNull { it.name.length }
            if (match==null) taps.removeAt(0).adjust() else {
                val ok=dispatch(match)
                repeat(match.name.length) { val p=taps.removeAt(0); if(!ok) p.adjust() }
            }
        }
        expires=Long.MAX_VALUE
    }
    val deadline:Long get() = minOf(expires,held.values.filterNot { it.done }
        .minOfOrNull { it.time+holdMs } ?: Long.MAX_VALUE)
    fun tick(now:Long) {
        if(now>=expires) commit()
        held.values.filter { !it.done && now-it.time>=holdMs }.forEach { p ->
            commit()
            p.done=true
            val long=Trigger.valueOf(p.key+"H")
            if(long !in targets || !dispatch(long)) { p.repeating=true; p.adjust() }
        }
    }
    fun down(key:Char,now:Long,c:Config,eligible:Set<Trigger>,repeat:Boolean=false):Boolean {
        tick(now)
        held[key]?.let { p ->
            if(repeat) {
                if(p.repeating) p.adjust()
                return p.consume
            }
            held.remove(key) // lost release
        }
        if(repeat) return false
        if(held.isEmpty() && taps.isEmpty()) {
            targets=eligible.filter { it.key }.toSet()
            holdMs=c.hold
            interval=c.gap
        }
        val other=held.values.firstOrNull()
        val chord=other!=null && !other.done && now-other.time in 0..140 && Trigger.BOTH in targets
        if(chord || !longer(token()) || targets.none { it.name.startsWith(token()+key) }) commit()
        val capture=targets.any { it==Trigger.BOTH || it.name.startsWith(key) || it.name.startsWith(token()+key) }
        val p=Press(key,now,c.on("custom") && capture)
        held[key]=p
        if(chord) {
            other!!.done=true
            p.done=true
            if(!dispatch(Trigger.BOTH)) { other.adjust(); p.adjust() }
        } else if(capture) expires=Long.MAX_VALUE
        return p.consume
    }
    fun up(key:Char,now:Long,cancel:Boolean=false):Boolean {
        tick(now)
        val p=held.remove(key) ?: return false
        if(!p.done && !cancel) {
            if(targets.none { it.name.startsWith(token()+key) }) commit()
            taps.add(p)
            if(longer(token())) expires=now+interval else commit()
        } else if(taps.isNotEmpty()) commit()
        return p.consume
    }
    fun reset() {
        held.clear()
        taps.clear()
        expires=Long.MAX_VALUE
    }
}
