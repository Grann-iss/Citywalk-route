package com.citywalk.app.replay;

import com.citywalk.app.data.local.MotionWindowEntity;
import com.citywalk.app.data.local.TrackPointEntity;
import com.citywalk.app.domain.MotionStateEstimator;
import com.citywalk.app.domain.ShadowDecision;
import com.citywalk.app.domain.ShadowTrackProcessor;
import com.citywalk.app.domain.TrackReplay;
import com.citywalk.app.domain.ReplayAlgorithm;
import com.citywalk.app.domain.ReplayResult;
import com.citywalk.app.domain.ReplayEdge;
import com.citywalk.app.domain.SensorCompleteness;
import com.citywalk.app.diagnostics.MotionWindows;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.LinkedHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Host JVM replay of the exact pure Kotlin P2/P3 rules used by diagnostic export. */
public final class ReplayDiagnosticZip {
    private static List<Map<String,String>> rows(ZipFile zip, String name) throws Exception {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) return Collections.emptyList();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (header == null) return Collections.emptyList();
            String[] names = header.split(",", -1);
            List<Map<String,String>> out = new ArrayList<>();
            String line;
            while ((line = reader.readLine()) != null) {
                String[] values = line.split(",", -1);
                Map<String,String> row = new HashMap<>();
                for (int i=0; i<names.length && i<values.length; i++) row.put(names[i],values[i]);
                out.add(row);
            }
            return out;
        }
    }
    private static String value(Map<String,String> row, String name) { return row.getOrDefault(name, ""); }
    private static Double nullableDouble(Map<String,String> row, String name) {
        String s=value(row,name); return s.isEmpty()?null:Double.valueOf(s);
    }
    private static Float nullableFloat(Map<String,String> row, String name) {
        String s=value(row,name); return s.isEmpty()?null:Float.valueOf(s);
    }
    private static Long nullableLong(Map<String,String> row, String name) {
        String s=value(row,name); return s.isEmpty()?null:Long.valueOf(s);
    }
    private static Integer nullableInt(Map<String,String> row, String name) {
        String s=value(row,name); return s.isEmpty()?null:Integer.valueOf(s);
    }
    private static Map<String,String> segmentReasons(ZipFile zip, List<TrackPointEntity> points) throws Exception {
        Map<String,Long> starts=new LinkedHashMap<>();
        for(TrackPointEntity p:points) starts.putIfAbsent(p.getTrackSegmentId(),p.getReceivedAt());
        Map<String,String> reasons=new HashMap<>();
        if(starts.isEmpty()) return reasons;
        reasons.put(starts.keySet().iterator().next(),"start");
        ZipEntry entry=zip.getEntry("events.jsonl");
        if(entry==null) return reasons;
        List<Long> times=new ArrayList<>(); List<String> details=new ArrayList<>();
        Pattern time=Pattern.compile("\\\"wallMs\\\":(\\d+)");
        Pattern detail=Pattern.compile("\\\"detail\\\":\\\"([^\\\"]+)\\\"");
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(zip.getInputStream(entry),StandardCharsets.UTF_8))) {
            String line;
            while((line=reader.readLine())!=null) if(line.contains("\"type\":\"track_segment_started\"")) {
                Matcher t=time.matcher(line),d=detail.matcher(line);
                if(t.find()&&d.find()) { times.add(Long.parseLong(t.group(1))); details.add(d.group(1)); }
            }
        }
        for(Map.Entry<String,Long> start:starts.entrySet()) {
            if(reasons.containsKey(start.getKey())) continue;
            long best=15_001;int nearest=-1;
            for(int i=0;i<times.size();i++) {
                long delta=Math.abs(times.get(i)-start.getValue());
                if(delta<best) {best=delta;nearest=i;}
            }
            if(nearest>=0) reasons.put(start.getKey(),details.get(nearest));
        }
        return reasons;
    }
    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args[0].isEmpty()) throw new IllegalArgumentException("Pass -PdiagnosticZip=<path> to runCitywalkReplay");
        try (ZipFile zip = new ZipFile(args[0])) {
            List<Map<String,String>> raw = rows(zip,"points.csv");
            if (raw.isEmpty()) throw new IllegalArgumentException("points.csv missing or empty");
            if (!raw.get(0).containsKey("latitude")) throw new IllegalArgumentException("Export with coordinates for spatial replay");
            List<TrackPointEntity> points = new ArrayList<>();
            for (Map<String,String> p : raw) {
                long seq=Long.parseLong(value(p,"sequence"));
                String epoch=value(p,"captureEpochId");
                points.add(new TrackPointEntity("replay-"+seq,"replay",value(p,"segmentId"),seq,
                    Double.parseDouble(value(p,"latitude")),Double.parseDouble(value(p,"longitude")),
                    value(p,"coordinateSystem"),value(p,"source"),nullableFloat(p,"accuracyM"),
                    nullableFloat(p,"speedMetersPerSecond"),nullableDouble(p,"altitudeMeters"),
                    Long.parseLong(value(p,"recordedAtMs")),Long.parseLong(value(p,"receivedAtMs")),
                    Long.parseLong(value(p,"elapsedRealtimeNanos")),
                    Boolean.parseBoolean(value(p,"acceptedForDistance")),
                    value(p,"rejectionReason").isEmpty()?null:value(p,"rejectionReason"),
                    Double.parseDouble(value(p,"distanceFromPreviousMeters")),
                    epoch.isEmpty()?null:epoch,nullableLong(p,"receivedElapsedNanos"),nullableFloat(p,"speedAccuracyMps")));
            }
            boolean rawOnly=args.length>=4 && "raw".equals(args[3]);
            List<MotionWindowEntity> windows = new ArrayList<>();
            for (Map<String,String> w : rawOnly?Collections.<Map<String,String>>emptyList():rows(zip,"motion_windows.csv")) {
                String epoch=value(w,"captureEpochId"); long start=Long.parseLong(value(w,"startElapsedNs"));
                windows.add(new MotionWindowEntity(epoch+"-"+start,"replay",epoch,start,
                    Long.parseLong(value(w,"endElapsedNs")),nullableInt(w,"sensorType"),
                    Integer.parseInt(value(w,"sampleCount")),Integer.parseInt(value(w,"expectedCount")),
                    nullableDouble(w,"coverage"),nullableDouble(w,"magnitudeMean"),
                    nullableDouble(w,"magnitudeStd"),nullableDouble(w,"magnitudeMax"),
                    nullableInt(w,"stepCount"),value(w,"stepAvailability"),
                    Boolean.parseBoolean(value(w,"gapFlag")),Boolean.parseBoolean(value(w,"finalized")),
                    Boolean.parseBoolean(value(w,"partial")),Integer.parseInt(value(w,"featureVersion"))));
            }
            if(rawOnly) {
                ZipEntry rawEntry=zip.getEntry("accelerometer.csv");
                if(rawEntry==null) throw new IllegalArgumentException("accelerometer.csv missing");
                try(BufferedReader reader=new BufferedReader(new InputStreamReader(zip.getInputStream(rawEntry),StandardCharsets.UTF_8))) {
                    reader.readLine(); String line; MotionWindows reducer=null; long last=0;
                    String epoch=points.stream().map(TrackPointEntity::getCaptureEpochId).filter(s->s!=null&&!s.isEmpty()).findFirst().orElse("raw");
                    while((line=reader.readLine())!=null) {
                        String[] v=line.split(",",-1); if(v.length<6) continue;
                        long event=Long.parseLong(v[0]),received=Long.parseLong(v[1]);
                        if(reducer==null) reducer=new MotionWindows("replay",epoch,event,1,false,50,5_000_000_000L,2_000_000_000L);
                        windows.addAll(reducer.acceleration(event,received,Float.parseFloat(v[3]),Float.parseFloat(v[4]),Float.parseFloat(v[5])));
                        last=event;
                    }
                    if(reducer!=null) windows.addAll(reducer.flush(last+1));
                }
                System.out.println("rawAccelDerivedWindows="+windows.size());
            }
            List<ShadowDecision> decisions=ShadowTrackProcessor.INSTANCE.process(points,
                MotionStateEstimator.INSTANCE.estimate(windows));
            Map<String,Integer> counts=new TreeMap<>();
            for (ShadowDecision d:decisions) counts.merge(d.getAction().name(),1,Integer::sum);
            long accepted=points.stream().filter(TrackPointEntity::getAcceptedForDistance).count();
            double distance=points.stream().mapToDouble(TrackPointEntity::getDistanceFromPreviousMeters).sum();
            double shadowDistance=decisions.stream().mapToDouble(ShadowDecision::getShadowDistanceMeters).sum();
            System.out.println("points="+points.size()+" accepted="+accepted+" baselineMeters="+distance);
            System.out.println("windows="+windows.size()+" shadowMeters="+shadowDistance+" shadow="+counts);
            SensorCompleteness availability=rawOnly?SensorCompleteness.RAW_ACCEL_ONLY:windows.isEmpty()?SensorCompleteness.NONE:
                windows.stream().anyMatch(w->w.getStepCount()!=null && "REGISTERED".equals(w.getStepAvailability()))?
                    SensorCompleteness.WINDOWS_WITH_STEPS:SensorCompleteness.WINDOWS_NO_STEPS;
            Map<String,String> reasons=segmentReasons(zip,points);
            ReplayResult a=TrackReplay.INSTANCE.run(points,windows,availability,ReplayAlgorithm.A);
            ReplayResult b=TrackReplay.INSTANCE.run(points,windows,availability,ReplayAlgorithm.B);
            ReplayResult c=TrackReplay.INSTANCE.run(points,windows,availability,ReplayAlgorithm.C);
            ReplayResult c2=TrackReplay.INSTANCE.run(points,windows,availability,ReplayAlgorithm.C2,reasons);
            ReplayResult c3=TrackReplay.INSTANCE.run(points,windows,availability,ReplayAlgorithm.C3,reasons);
            Map<Long,Long> watermarks=new HashMap<>();
            for(var row:rows(zip,"live_observations.csv")) watermarks.put(Long.valueOf(value(row,"sequence")),Long.valueOf(value(row,"windowEndNs")));
            ReplayResult live=com.citywalk.app.domain.LiveTrackFilter.INSTANCE.run(points,windows,availability,reasons,watermarks);
            System.out.println("LIVE full meters="+live.getDistanceMeters()+" transfers="+live.getDisplayTransfers().size());
            System.out.println("C3 full meters="+c3.getDistanceMeters()+" transfers="+c3.getDisplayTransfers().size());
            System.out.println("ABC full meters="+a.getDistanceMeters()+","+b.getDistanceMeters()+","+c.getDistanceMeters());
            System.out.println("C2 full meters="+c2.getDistanceMeters()+" candidates="+c2.getStayCandidates().size()+
                " confirmed="+c2.getStayCandidates().stream().filter(s->s.getConfirmed()).count()+
                " transfers="+c2.getDisplayTransfers().size()+" segmentReasons="+reasons.size());
            for(var stay:c2.getStayCandidates())
                System.out.println("C2 stay="+stay.getStartSequence()+"->"+stay.getEndSequence()+
                    " anchor="+stay.getAnchorSequence()+" confirmed="+stay.getConfirmed());
            for(var transfer:c2.getDisplayTransfers())
                System.out.println("C2 displayTransfer="+transfer.getFromSequence()+"->"+transfer.getToSequence()+
                    " straightLineMeters="+transfer.getStraightLineMeters()+" creditedMeters=0");
            if(args.length>=5 && !args[4].isEmpty()) {
                try(java.io.PrintWriter writer=new java.io.PrintWriter(java.nio.file.Files.newBufferedWriter(java.nio.file.Path.of(args[4]),StandardCharsets.UTF_8))) {
                    writer.println("sequence,receivedAtMs,latitude,longitude,segmentId,aAction,bAction,cAction,c2Action,aMeters,bMeters,cMeters,c2Meters,aFrom,bFrom,cFrom,c2From,c2Reason,c3Action,c3Meters,c3From,c3Reason,liveAction,liveMeters,liveFrom,liveReason");
                    for(int i=0;i<points.size();i++) {
                        ReplayEdge e3=c3.getEdges().get(i), el=live.getEdges().get(i);
                        TrackPointEntity p=points.get(i);
                        ReplayEdge ae=a.getEdges().get(i),be=b.getEdges().get(i),ce=c.getEdges().get(i),de=c2.getEdges().get(i);
                        writer.println(p.getSequence()+","+p.getReceivedAt()+","+p.getLatitude()+","+p.getLongitude()+","+
                            p.getTrackSegmentId()+","+ae.getAction()+","+be.getAction()+","+ce.getAction()+","+de.getAction()+","+
                            ae.getMeters()+","+be.getMeters()+","+ce.getMeters()+","+de.getMeters()+","+
                            (ae.getFromSequence()==null?"":ae.getFromSequence())+","+
                            (be.getFromSequence()==null?"":be.getFromSequence())+","+
                            (ce.getFromSequence()==null?"":ce.getFromSequence())+","+
                            (de.getFromSequence()==null?"":de.getFromSequence())+","+de.getReason()+","+
                            e3.getAction()+","+e3.getMeters()+","+(e3.getFromSequence()==null?"":e3.getFromSequence())+","+e3.getReason()+","+el.getAction()+","+el.getMeters()+","+(el.getFromSequence()==null?"":el.getFromSequence())+","+el.getReason());
                    }
                }
                try(var writer=new java.io.PrintWriter(args[4]+".transfers.csv",StandardCharsets.UTF_8)) {
                    writer.println("fromSequence,toSequence,straightLineMeters,reason");
                    for(var t:live.getDisplayTransfers()) writer.println(t.getFromSequence()+","+t.getToSequence()+","+t.getStraightLineMeters()+","+t.getReason());
                }
                System.out.println("edgeCsv="+args[4]);
            }
            if(args.length>=3 && !args[1].isEmpty() && !args[2].isEmpty()) {
                long from=Long.parseLong(args[1]),to=Long.parseLong(args[2]);
                java.util.Set<Long> selected=new java.util.HashSet<>();
                for(TrackPointEntity p:points) if(p.getReceivedAt()>=from && p.getReceivedAt()<=to) selected.add(p.getSequence());
                for(ReplayResult run:new ReplayResult[]{a,b,c,c2,c3,live}) {
                    double meters=0; int kept=0,suppressed=0;
                    for(ReplayEdge edge:run.getEdges()) if(selected.contains(edge.getSequence())) {
                        if(edge.getFromSequence()!=null && selected.contains(edge.getFromSequence())) meters+=edge.getMeters();
                        if(edge.getAction()==com.citywalk.app.domain.EdgeAction.KEEP) kept++;
                        if(edge.getAction()==com.citywalk.app.domain.EdgeAction.SUPPRESS_STAY) suppressed++;
                    }
                    System.out.println("ABC slice "+run.getAlgorithm()+" meters="+meters+" kept="+kept+" suppressed="+suppressed);
                }
            }
            List<Map<String,String>> expected=rows(zip,"shadow_decisions.csv");
            if (!rawOnly && !expected.isEmpty()) {
                if (expected.size()!=decisions.size()) throw new IllegalStateException("shadow row count differs");
                for (int i=0;i<expected.size();i++) {
                    if (!value(expected.get(i),"shadowAction").equals(decisions.get(i).getAction().name()))
                        throw new IllegalStateException("shadow action differs at sequence "+decisions.get(i).getSequence());
                    if (Math.abs(Double.parseDouble(value(expected.get(i),"shadowDistanceMeters"))-
                            decisions.get(i).getShadowDistanceMeters())>0.01)
                        throw new IllegalStateException("shadow distance differs at sequence "+decisions.get(i).getSequence());
                }
                System.out.println("exportedShadowComparison=identical");
            }
        }
    }
}
