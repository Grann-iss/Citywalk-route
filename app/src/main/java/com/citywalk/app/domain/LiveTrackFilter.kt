package com.citywalk.app.domain

import com.citywalk.app.data.local.MotionWindowEntity
import com.citywalk.app.data.local.TrackPointEntity
import kotlin.math.abs
import kotlin.math.max

/** Causal reducer: each decision sees only persisted windows available at that callback.
 * Only the latest 60 seconds may be revised while confirming a stay/reacquisition.
 * No finish-time pass. Original points and A distances are never changed.
 */
object LiveTrackFilter {
    private const val NS = 1_000_000_000L
    private data class Evidence(val valid: Int, val low: Int, val high: Int, val steps: Int, val stepped: Int, val known: Boolean) {
        val quiet get() = valid >= 4 && low >= 4 && high <= 1 && (!known || steps == 0)
        val walk get() = known && steps >= 6 && stepped >= 2
    }
    private data class Leg(val a: TrackPointEntity, val b: TrackPointEntity) {
        val meters = TrackReplayC2.distance(a,b)
        val seconds = (b.elapsedRealtimeNanos-a.elapsedRealtimeNanos)/1e9
        val speed = meters/seconds
        val v0 = a.speedMetersPerSecond?.toDouble() ?: -1.0
        val v1 = b.speedMetersPerSecond?.toDouble() ?: -1.0
        val coherent get() = seconds in 1.0..15.0 && v0 >= 0 && v1 >= 0 &&
            abs(v1-v0) <= 4*seconds &&
            abs(speed-(v0+v1)/2) <= max(3.0, minOf(6.0,max(a.speedAccuracyMps ?: 3f,b.speedAccuracyMps ?: 3f).toDouble()) + .2*speed) &&
            max(a.speedAccuracyMps ?: 3f,b.speedAccuracyMps ?: 3f) <= 10 &&
            (speed <= 8 || max(v0,v1) >= 8)
        val progress get() = coherent && speed >= .8 && max(v0,v1) >= .8
    }

    @JvmOverloads
    fun run(points: List<TrackPointEntity>, windows: List<MotionWindowEntity>, completeness: SensorCompleteness,
            reasons: Map<String,String>, watermarks: Map<Long,Long> = emptyMap()): ReplayResult {
        val byEpoch = windows.groupBy { it.captureEpochId }.mapValues { (_,v) -> v.sortedBy { it.endElapsedNs } }
        val edges = mutableListOf<ReplayEdge>()
        val indices = mutableMapOf<Long,Int>()
        val bySequence = points.associateBy { it.sequence }
        val transfers = mutableListOf<DisplayTransfer>()
        val stays = mutableListOf<StayCandidate>()
        var previous: TrackPointEntity? = null
        var trusted: TrackPointEntity? = null
        var epoch: String? = null
        var segment: String? = null
        var highWater = Long.MIN_VALUE
        var recovering = true
        var staying = false
        var stayStart: Long? = null
        var lastMovingNs = 0L
        val pending = mutableListOf<Leg>()
        val recent = ArrayDeque<Pair<TrackPointEntity,Evidence>>()
        fun evidence(p: TrackPointEntity): Evidence {
            // Legacy archives lack receipt watermarks: conservative 3s finalization delay.
            val available = watermarks[p.sequence] ?: ((p.receivedElapsedNanos ?: p.elapsedRealtimeNanos)-3*NS)
            val at = minOf(p.elapsedRealtimeNanos,available)
            val rows = byEpoch[p.captureEpochId].orEmpty()
            // Binary search avoids scanning a full day on every callback.
            var lo=0; var hi=rows.size
            while(lo<hi) { val mid=(lo+hi)/2; if(rows[mid].endElapsedNs<=at) lo=mid+1 else hi=mid }
            val valid = rows.subList(maxOf(0,lo-8),lo).filter {
                it.endElapsedNs > p.elapsedRealtimeNanos-35*NS && it.finalized && !it.partial && !it.gapFlag &&
                    (it.coverage ?: 0.0)>=.8 && it.magnitudeStd!=null
            }
            return Evidence(valid.size,valid.count { it.magnitudeStd!!<.25 },valid.count { it.magnitudeStd!!>=.8 },
                valid.sumOf { it.stepCount ?: 0 },valid.count { (it.stepCount ?: 0)>0 },
                valid.isNotEmpty() && valid.all { it.stepCount!=null && it.stepAvailability=="REGISTERED" })
        }
        fun set(p: TrackPointEntity, action: EdgeAction, reason: String, a: TrackPointEntity?=null, meters: Double=0.0) {
            edges[indices.getValue(p.sequence)] = ReplayEdge(p.sequence,a?.sequence,action,meters,reason)
        }
        fun transfer(a: TrackPointEntity?, b: TrackPointEntity, e: Evidence) {
            if(a==null || a.sequence>=b.sequence) return
            val meters=TrackReplayC2.distance(a,b)
            if(meters<3) return
            val dt=(b.elapsedRealtimeNanos-a.elapsedRealtimeNanos)/1e9
            val tiny=dt in 0.0..15.0 && meters<=12 && e.walk &&
                (a.accuracyMeters ?: 999f)<=10 && (b.accuracyMeters ?: 999f)<=10
            transfers += DisplayTransfer(a.sequence,b.sequence,meters,
                if(tiny) "live_tiny_visual_bridge" else "live_uncertain_transfer")
        }
        for(p in points.sortedBy { it.sequence }) {
            indices[p.sequence]=edges.size
            edges += ReplayEdge(p.sequence,null,EdgeAction.REJECTED,0.0,"pending")
            val hard = epoch!=p.captureEpochId || (segment!=null && segment!=p.trackSegmentId &&
                reasons[p.trackSegmentId] !in setOf("location_gap","accepted_point_gap"))
            if(hard) {
                previous=null; trusted=null; pending.clear(); recent.clear(); recovering=true
                staying=false; stayStart=null; highWater=Long.MIN_VALUE; lastMovingNs=0
            }
            epoch=p.captureEpochId; segment=p.trackSegmentId
            val invalid=when {
                p.sourceType!="gps" -> "network_source"
                !p.latitude.isFinite() || !p.longitude.isFinite() || p.latitude !in -90.0..90.0 || p.longitude !in -180.0..180.0 -> "invalid_coordinate"
                p.elapsedRealtimeNanos<=0 || p.recordedAt>p.receivedAt+5000 || p.rejectionReason=="stale_time" -> "invalid_time"
                p.elapsedRealtimeNanos<=highWater -> "isolated_old_or_duplicate_fix"
                (p.receivedElapsedNanos ?: p.elapsedRealtimeNanos)-p.elapsedRealtimeNanos > 15*NS -> "stale_callback"
                p.accuracyMeters==null || p.accuracyMeters !in 0f..30f -> "low_accuracy"
                else -> null
            }
            if(invalid!=null) { set(p,EdgeAction.REJECTED,invalid); continue }
            highWater=p.elapsedRealtimeNanos
            val e=evidence(p)
            recent.addLast(p to e)
            while(recent.isNotEmpty() && p.elapsedRealtimeNanos-recent.first().first.elapsedRealtimeNanos>60*NS) recent.removeFirst()
            val a=previous
            previous=p
            val leg=a?.let { Leg(it,p) }
            if(a==null || leg!!.seconds>30 || p.recordedAt-a.recordedAt !in 1L..30_000L) {
                recovering=true; pending.clear()
            }
            if(leg!=null && leg.seconds in 1.0..15.0) {
                pending += leg
                while(pending.size>5) pending.removeAt(0)
            } else pending.clear()
            val group=pending.takeLast(3)
            val coherentRun=group.size==3 && group.all { it.progress } &&
                group.zipWithNext().all { (l,r) -> l.b.sequence==r.a.sequence &&
                    TrackReplayC2.distance(l.a,r.b)>=(l.meters+r.meters)*.55 } &&
                TrackReplayC2.distance(group.first().a,p)>=group.sumOf { it.meters }*.65
            val pedestrianRun=group.size==3 && e.walk && group.all {
                it.seconds in 1.0..10.0 && it.speed in .3..2.5 &&
                    (it.a.accuracyMeters ?: 999f)<=15 && (it.b.accuracyMeters ?: 999f)<=15
            } && TrackReplayC2.distance(group.first().a,p)>=group.sumOf { it.meters }*.6
            val strongRun = coherentRun && group.count { it.speed>=4 && max(it.v0,it.v1)>=5 }>=2
            val slowRun = pending.size==5 && p.elapsedRealtimeNanos-pending.first().a.elapsedRealtimeNanos<=60*NS && pending.all {
                it.progress && it.v0>=1 && it.v1>=1 &&
                    max(it.a.speedAccuracyMps ?: 3f,it.b.speedAccuracyMps ?: 3f)<=3 &&
                    abs(it.speed-(it.v0+it.v1)/2)<=1.5
            } && TrackReplayC2.distance(pending.first().a,p)>=max(40.0,
                2.0*((pending.first().a.accuracyMeters ?: 30f)+(p.accuracyMeters ?: 30f))) &&
                TrackReplayC2.distance(pending.first().a,p)>=pending.sumOf { it.meters }*.85
            val confirmation = if(slowRun) pending.toList() else group
            val established = lastMovingNs>0 && p.elapsedRealtimeNanos-lastMovingNs<=90*NS
            val moving=strongRun || slowRun || pedestrianRun || (e.valid==0 && coherentRun) || (established && leg?.progress==true)
            if(moving) lastMovingNs=p.elapsedRealtimeNanos
            // Stationary evidence cannot veto coherent vehicle motion or a brief red light.
            val quiet=e.quiet && !moving && (lastMovingNs==0L || p.elapsedRealtimeNanos-lastMovingNs>30*NS)
            if(quiet) {
                if(!staying) {
                    stayStart=p.sequence
                    val retro=recent.toList().asReversed().takeWhile { (q,r) ->
                        r.valid>=4 && !r.walk && r.steps<=2 && r.high<=1 &&
                            edges[indices.getValue(q.sequence)].reason !in setOf("continuous_fast_motion","continuous_motion")
                    }
                    for((q,_) in retro) {
                        val old=edges[indices.getValue(q.sequence)]
                        if(old.reason !in setOf("continuous_fast_motion","continuous_motion")) {
                            set(q,EdgeAction.SUPPRESS_STAY,"confirmed_low_motion")
                            stayStart=q.sequence
                        }
                    }
                    val removed=retro.map { it.first.sequence }.toSet()
                    if(trusted?.sequence in removed) {
                        val lastKept=edges.lastOrNull { it.action==EdgeAction.KEEP }
                        trusted=bySequence[lastKept?.sequence]
                    }
                    transfers.removeAll { it.fromSequence in removed || it.toSequence in removed }
                }
                staying=true; recovering=true
                set(p,EdgeAction.SUPPRESS_STAY,"confirmed_low_motion")
                if(stays.lastOrNull()?.startSequence==stayStart) stays.removeAt(stays.lastIndex)
                stays += StayCandidate(stayStart!!,p.sequence,trusted?.sequence ?: stayStart!!,true,"live_low_motion")
                continue
            }
            if(staying && !moving && !e.walk) {
                set(p,EdgeAction.SUPPRESS_STAY,"stay_until_motion_evidence")
                // Unknown motion evidence ages out into recovery, never into trusted motion.
                if(e.valid==0 && recent.none { it.second.valid>=4 }) staying=false
                continue
            }
            if(staying) { staying=false; recovering=true }
            if(recovering || leg==null || (leg.speed>8 && !moving) || ((p.accuracyMeters ?: 999f)>15 && !coherentRun) ||
                !leg.coherent && leg.speed>2.5) {
                set(p,EdgeAction.SUPPRESS_RECOVERY,"awaiting_consistent_fixes")
                if(!moving) { recovering=true; continue }
                val first=confirmation.first().a
                // Do not draw the initial recovery run when position displacement disagrees with speed.
                if((first.accuracyMeters ?: 999f)>15 && !coherentRun) continue
                transfer(trusted,first,e)
                if(edges[indices.getValue(first.sequence)].action != EdgeAction.KEEP)
                    set(first,EdgeAction.BREAK,"confirmed_recovery_anchor")
                for(l in confirmation) set(l.b,EdgeAction.KEEP,
                    if(l.speed>8) "continuous_fast_motion" else "continuous_motion",l.a,l.meters)
                trusted=p; recovering=false
                continue
            }
            // A short zero-speed interval retains the last trusted coordinate as its anchor.
            if(leg.v0 in 0.0..0.5 && leg.v1 in 0.0..0.5 && leg.speed<=1 && !e.walk) {
                set(p,EdgeAction.SUPPRESS_STAY,"short_stop")
                continue
            }
            val start=trusted
            if(start!=null && start.sequence!=a.sequence) {
                transfer(start,a,e)
            }
            set(p,EdgeAction.KEEP,if(moving) "continuous_motion" else "gps_continuity",a,leg.meters)
            trusted=p
        }
        // A provisional transfer disappears once the arrived evidence establishes a green path.
        val kept=edges.filter { it.action==EdgeAction.KEEP && it.fromSequence!=null }
        val vertices=kept.flatMap { listOf(it.fromSequence!!,it.sequence) }.toSet()
        val next=kept.associate { it.fromSequence!! to it.sequence }
        val visibleTransfers=transfers.distinct().filter { t ->
            if(t.fromSequence !in vertices || t.toSequence !in vertices) false else {
                var seq=t.fromSequence
                while(seq<t.toSequence && next[seq]!=null) seq=next.getValue(seq)
                seq!=t.toSequence
            }
        }
        return ReplayResult(ReplayAlgorithm.LIVE,edges,completeness,1,stays,visibleTransfers)
    }
}
