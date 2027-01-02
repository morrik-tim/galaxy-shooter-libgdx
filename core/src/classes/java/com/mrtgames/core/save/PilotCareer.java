package com.mrtgames.core.save;

import com.mrtgames.core.coop.GameDataDirectory;
import com.mrtgames.core.coop.GameMode;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Журнал завершённых забегов. Повторный снимок результата не увеличивает статистику. */
public final class PilotCareer {
    public record Result(String runId,String channel,GameMode mode,int team,int score,int kills,
                         int bosses,int deaths,int rescues,int wave,int ticks) {
        public Result {
            UUID.fromString(runId);
            if (!Set.of("stable","experimental").contains(channel) || mode==null || team<1 || team>4
                    || score<0 || kills<0 || bosses<0 || deaths<0 || rescues<0 || wave<1 || ticks<0)
                throw new IllegalArgumentException("Некорректный результат карьеры");
        }
        public String encode() {
            return String.join(",",channel,mode.name(),""+team,""+score,""+kills,""+bosses,
                    ""+deaths,""+rescues,""+wave,""+ticks);
        }
        public static Result decode(String id,String data) {
            String[] v=data.split(",",-1);
            if (v.length!=10) throw new IllegalArgumentException("Формат карьеры");
            return new Result(id,v[0],GameMode.valueOf(v[1]),Integer.parseInt(v[2]),Integer.parseInt(v[3]),
                    Integer.parseInt(v[4]),Integer.parseInt(v[5]),Integer.parseInt(v[6]),Integer.parseInt(v[7]),
                    Integer.parseInt(v[8]),Integer.parseInt(v[9]));
        }
    }
    public record Totals(long runs,long score,long kills,long bosses,long deaths,long rescues,int wave,long ticks) {}
    public record Entry(Result result,String status) {}
    public synchronized List<Entry> history(String channel,GameMode mode,boolean cooperative) throws IOException {
        Properties data=read(); List<Entry> entries=new ArrayList<>();
        for(String key:data.stringPropertyNames()) if(key.startsWith("run.") || key.startsWith("pending.")) {
            boolean pending=key.startsWith("pending.");
            String id=key.substring(pending?8:4);
            try {
                Result result=Result.decode(id,data.getProperty(key));
                if(result.channel().equals(channel) && result.mode()==mode && (result.team()>1)==cooperative) {
                    String status=pending?"pending":data.getProperty("status."+id,"completed");
                    entries.add(new Entry(result,status.equals("network-interrupted")?"interrupted":status));
                }
            } catch(RuntimeException e) { throw new IOException("Повреждена история карьеры",e); }
        }
        entries.sort(Comparator.comparing(e->e.result().runId()));
        return List.copyOf(entries);
    }
    private final Path file;
    private final String pilot;
    public PilotCareer(String pilot) { this(GameDataDirectory.resolve("pilot-career.properties"),pilot); }
    public PilotCareer(Path file,String pilot) { this.file=file; this.pilot=UUID.fromString(pilot).toString(); }
    private Properties read() throws IOException {
        Properties data=new Properties();
        if (Files.exists(file)) try (var in=Files.newBufferedReader(file)) { data.load(in); }
        if (!pilot.equals(data.getProperty("pilot",pilot))) throw new IOException("UUID журнала не совпадает с профилем");
        if (!"1".equals(data.getProperty("schema","1"))) throw new IOException("Неизвестная версия карьеры");
        data.setProperty("pilot",pilot); data.setProperty("schema","1");
        if (expire(data,System.currentTimeMillis())) write(data);
        return data;
    }
    private static boolean expire(Properties data,long now) throws IOException {
        boolean changed=false;
        for(String key:new HashSet<>(data.stringPropertyNames())) if(key.startsWith("reserve.")) {
            long deadline;
            try { deadline=Long.parseLong(data.getProperty(key)); }
            catch(NumberFormatException e) { throw new IOException("Повреждён срок резерва карьеры",e); }
            if(deadline>now) continue;
            String id=key.substring(8), value=(String)data.remove("pending."+id);
            data.remove(key);
            if(value!=null && !data.containsKey("run."+id)) {
                data.setProperty("run."+id,value);
                data.setProperty("status."+id,"network-interrupted");
            }
            changed=true;
        }
        return changed;
    }
    public synchronized void expireReservations(long now) throws IOException {
        Properties data=read(); if(expire(data,now)) write(data);
    }
    public synchronized boolean record(Result result) throws IOException {
        Properties data=read();
        String key="run."+result.runId();
        if("practice".equals(data.getProperty("status."+result.runId()))) return false;
        if (data.containsKey(key) && !"network-interrupted".equals(data.getProperty("status."+result.runId()))) return false;
        String old=data.getProperty(key,data.getProperty("pending."+result.runId()));
        if(old!=null && Result.decode(result.runId(),old).ticks()>result.ticks()) return false;
        data.setProperty(key,result.encode());
        data.remove("pending."+result.runId());
        data.remove("reserve."+result.runId());
        data.setProperty("status."+result.runId(),"completed");
        write(data);
        return true;
    }
    /** Сетевой снимок заменяет вклад, а не суммируется с ним. Время участия служит монотонной ревизией. */
    public synchronized void networkPending(Result result) throws IOException {
        Properties data=read(); String id=result.runId();
        if(Set.of("completed","practice","interrupted").contains(data.getProperty("status."+id,""))) return;
        String old=data.getProperty("pending."+id,data.getProperty("run."+id));
        if(old!=null && Result.decode(id,old).ticks()>result.ticks()) return;
        data.remove("run."+id); data.remove("status."+id);
        data.setProperty("pending."+id,result.encode());
        data.setProperty("reserve."+id,Long.toString(System.currentTimeMillis()+300_000L));
        write(data);
    }
    /** Явный выход завершает вклад; разрыв соединения оставляет резерв до истечения срока. */
    public synchronized void networkLeave(Result result,boolean reserve) throws IOException {
        networkPending(result);
        if(reserve) return;
        Properties data=read();
        String id=result.runId(), value=(String)data.remove("pending."+id);
        data.remove("reserve."+id);
        if(value!=null) {
            data.setProperty("run."+id,value);
            data.setProperty("status."+id,"network-interrupted");
        }
        write(data);
    }
    public synchronized void discardNetwork(String run) throws IOException {
        Properties data=read();
        data.remove("pending."+run); data.remove("reserve."+run);
        if("network-interrupted".equals(data.getProperty("status."+run))) {
            data.remove("run."+run); data.remove("status."+run);
        }
        if(!data.containsKey("run."+run)) data.setProperty("status."+run,"practice");
        write(data);
    }
    /** Контрольная точка заменяет предыдущую; до завершения не входит в итоговую карьеру. */
    public synchronized void pending(Result result) throws IOException {
        Properties data=read();
        if(data.containsKey("run."+result.runId())) return;
        data.setProperty("pending."+result.runId(),result.encode());
        write(data);
    }
    public synchronized void discardPending(String run) throws IOException {
        Properties data=read();
        if(data.remove("pending."+run)!=null) write(data);
    }
    public synchronized boolean abandon(String run) throws IOException {
        Properties data=read();
        String value=(String)data.remove("pending."+run);
        if(value==null || data.containsKey("run."+run)) return false;
        Result.decode(run,value);
        data.setProperty("run."+run,value);
        data.setProperty("status."+run,"interrupted");
        write(data);
        return true;
    }
    public String soloId(long seed) {
        return UUID.nameUUIDFromBytes((pilot+":"+seed).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }
    public synchronized int checkpointTicks(String run,int wave) throws IOException {
        try { return Integer.parseInt(read().getProperty("clock."+run+"."+wave,"0")); }
        catch (NumberFormatException e) { throw new IOException("Повреждён таймер карьеры",e); }
    }
    public synchronized boolean practice(String run) throws IOException {
        return Boolean.parseBoolean(read().getProperty("practice."+run,"false"));
    }
    public synchronized void checkpoint(String run,int wave,int ticks,boolean practice) throws IOException {
        Properties data=read();
        data.setProperty("clock."+run+"."+wave,Integer.toString(ticks));
        if (practice) data.setProperty("practice."+run,"true");
        write(data);
    }
    private void write(Properties data) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp=Files.createTempFile(file.toAbsolutePath().getParent(),"career-",".tmp");
        try {
            try (var out=Files.newBufferedWriter(tmp)) { data.store(out,"Galaxy Shooter pilot career"); }
            try { Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(tmp); }
    }
    public synchronized Totals totals(String channel,GameMode mode,boolean cooperative) throws IOException {
        Properties data=read();
        long runs=0,score=0,kills=0,bosses=0,deaths=0,rescues=0,ticks=0; int wave=0;
        for (String key:data.stringPropertyNames()) if (key.startsWith("run.")) {
            Result r;
            try { r=Result.decode(key.substring(4),data.getProperty(key)); }
            catch (RuntimeException e) { throw new IOException("Повреждена запись карьеры",e); }
            if (!r.channel().equals(channel) || r.mode()!=mode || (r.team()>1)!=cooperative) continue;
            runs++; score+=r.score(); kills+=r.kills(); bosses+=r.bosses(); deaths+=r.deaths();
            rescues+=r.rescues(); ticks+=r.ticks(); wave=Math.max(wave,r.wave());
        }
        return new Totals(runs,score,kills,bosses,deaths,rescues,wave,ticks);
    }

    public synchronized long rating(String channel,GameMode mode,boolean cooperative) throws IOException {
        Properties data=read();
        long points=0;
        for(String key:data.stringPropertyNames()) if(key.startsWith("run.")) {
            try {
                Result result=Result.decode(key.substring(4),data.getProperty(key));
                if(result.channel().equals(channel) && result.mode()==mode && (result.team()>1)==cooperative)
                    points=Math.addExact(points,CareerRating.points(result));
            } catch(RuntimeException e) { throw new IOException("Некорректный результат рейтинга",e); }
        }
        return points;
    }
}
