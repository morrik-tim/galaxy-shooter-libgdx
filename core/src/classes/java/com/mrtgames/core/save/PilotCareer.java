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
        return data;
    }
    public synchronized boolean record(Result result) throws IOException {
        Properties data=read();
        String key="run."+result.runId();
        if (data.containsKey(key)) return false;
        data.setProperty(key,result.encode());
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
