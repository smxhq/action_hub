package dev.actionhub

import dev.actionhub.Trigger.*
import kotlin.math.*

/** Timestamps are sensor time in milliseconds. Hysteresis keeps a broad pulse from counting twice. */
class Motions(private val rules:Map<Trigger,Rule>, private val fire:(Trigger)->Unit) {
    private fun threshold(t:Trigger,base:Double) = base*(1.4-rules.getValue(t).sensitivity*.008)
    private fun active(t:Trigger)=rules[t]?.active==true
    private var until=0L
    private var flatSince=-1L
    private var faceDown=false
    private var stillSince=-1L
    private var readyUntil=-1L
    private val chop=Pulse()
    private val shake=Pulse()
    private val twist=Pulse()
    private class Pulse {
        var armed=true
        var last=-1000L
        var direction=0
        var count=0
        fun sample(now:Long,value:Double,limit:Double,needed:Int,maxGap:Int,alternate:Boolean):Boolean {
            if(abs(value)<limit*.45) armed=true
            if(!armed || abs(value)<limit || now-last<85) return false
            armed=false
            if(now-last>maxGap || (alternate && value.sign.toInt()==direction)) count=0
            direction=value.sign.toInt()
            last=now
            return ++count>=needed
        }
    }
    fun block(now:Long) { until=now+900; stillSince=-1; readyUntil=-1; flatSince=-1 }
    private fun emit(t:Trigger,now:Long) { block(now); until=now+1600; fire(t) }
    fun gyro(now:Long,y:Double) {
        if(now>=until && active(TWIST) && twist.sample(now,y,threshold(TWIST,4.2),2,520,true)) emit(TWIST,now)
    }
    fun accel(now:Long,x:Double,y:Double,z:Double) {
        if(now<until) return
        val impulse=abs(sqrt(x*x+y*y+z*z)-9.81)
        if(active(FLIP)) {
            if(z > -5) { faceDown=false; flatSince=-1 }
            if(!faceDown && z < -8.5 && impulse<1.2) {
                if(flatSince<0) flatSince=now
                if(now-flatSince>=threshold(FLIP,700.0)) { faceDown=true; return emit(FLIP,now) }
            } else flatSince=-1
        }
        if(active(PICKUP)) {
            if(impulse<.48 && z>8) {
                if(stillSince<0) stillSince=now
                if(now-stillSince>1800) readyUntil=now+900
            } else {
                stillSince=-1
                if(now<readyUntil && z in 0.0..7.0 && abs(y)>6 && impulse>threshold(PICKUP,.8))
                    return emit(PICKUP,now)
            }
        }
        if(active(CHOP) && chop.sample(now,if(abs(y)>abs(x)) y else 0.0,threshold(CHOP,19.0),2,550,false))
            return emit(CHOP,now)
        if(active(SHAKE) && shake.sample(now,x,threshold(SHAKE,13.0),3,390,true)) emit(SHAKE,now)
    }
}
