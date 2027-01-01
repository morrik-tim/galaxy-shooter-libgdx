package com.mrtgames.core.ranking;

import com.mrtgames.core.network.RelayConnection;
import com.mrtgames.core.coop.GameDataDirectory;
import com.mrtgames.core.coop.GameMode;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.mrtgames.core.save.ArcadeScores.Entry;
import com.mrtgames.core.save.Rankings;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** После записи на диск повторяем отправку с тем же идентификатором до подтверждения. */
public final class OnlineScores implements Rankings {
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r -> {
        var thread=new Thread(r,"score-upload");
        thread.setDaemon(true);
        return thread;
    });
    private final Path folder=GameDataDirectory.resolve("score-queue");
    private final String owner;
    private final String legacyOwner;
    private volatile boolean enabled;

    public OnlineScores() {
        var prefs=Gdx.app.getPreferences("GalaxyShooterSettings");
        owner=com.mrtgames.core.save.PilotIdentity.load(prefs.getString("pilotId","")).replace("-","");
        legacyOwner=prefs.getString("rankingId",owner);
        if (!prefs.contains("rankingId")) prefs.putString("rankingId",owner).flush();
        worker.scheduleWithFixedDelay(this::flush,5,20,TimeUnit.SECONDS);
    }

    private static String id() { return UUID.randomUUID().toString().replace("-",""); }

    private String scope(GameMode mode,int size) {
        return (com.mrtgames.core.coop.BuildInfo.CHANNEL.equals("experimental")?"lab":"stable")+"\t"+mode.name()+"\t"+size+"\t"+owner;
    }

    private JsonValue exchange(String command) throws Exception {
        try (var socket=RelayConnection.open()) {
            var out=socket.getOutputStream();
            out.write(("GSS100000000"+command+"\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            String line=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8)).readLine();
            if (line==null) throw new EOFException();
            return new JsonReader().parse(line);
        }
    }

    @Override public void enable(boolean value) {
        enabled=value;
    }

    @Override public boolean enqueue(GameMode mode,int size,Entry result) {
        return enqueue(mode,size,result,UUID.randomUUID().toString());
    }

    @Override public synchronized boolean enqueue(GameMode mode,int size,Entry result,String runId) {
        if (!enabled || com.mrtgames.core.coop.DeveloperAccess.enabled()
                || Boolean.getBoolean("galaxy.debugKeys")) return false;
        String run=UUID.fromString(runId).toString().replace("-","");
        String request="put\t"+scope(mode,size)+"\t"+run+"\t"+result.score()+"\t"+result.wave()+"\t"+result.name();
        try {
            Files.createDirectories(folder);
            if (Files.exists(folder.resolve(run+".pending"))) return true;
            Path tmp=Files.writeString(folder.resolve(run+".tmp"),request,StandardOpenOption.CREATE_NEW);
            Files.move(tmp,folder.resolve(run+".pending"));
            worker.execute(this::flush);
            return true;
        } catch (IOException e) {
            Gdx.app.error("Scores","Cannot queue score",e);
            return false;
        }
    }

    private void flush() {
        if (!enabled || !Files.isDirectory(folder)) return;
        try (var files=Files.newDirectoryStream(folder,"*.pending")) {
            int budget=3;
            for (var file:files) {
                if (!enabled || worker.isShutdown() || budget<=0) break;
                String request=Files.readString(file);
                String run=file.getFileName().toString().replace(".pending","");
                if (!request.startsWith("put\t") || !(request.contains("\t"+owner+"\t"+run+"\t")
                        || request.contains("\t"+legacyOwner+"\t"+run+"\t"))
                        || request.contains("\n") || request.length()>200) continue;
                budget--;
                if (run.equals(exchange(request).getString("ack",""))) Files.deleteIfExists(file);
            }
        } catch (Exception offline) {
            // Очередь остаётся на диске до следующего подключения.
        }
    }

    @Override public void top(GameMode mode,int size,Consumer<List<Row>> callback) {
        String request="top\t"+scope(mode,size)+(owner.equals(legacyOwner)?"":"\t"+legacyOwner);
        var query=new Thread(()->{
            try {
                var rows=new ArrayList<Row>();
                for (JsonValue item:exchange(request).require("rows")) {
                    rows.add(new Row(new Entry(item.getString("name"),item.getInt("score"),
                            item.getInt("wave")),item.getBoolean("mine")));
                }
                Gdx.app.postRunnable(()->callback.accept(rows));
            } catch (Exception unavailable) {
                Gdx.app.postRunnable(()->callback.accept(null));
            }
        },"score-query");
        query.setDaemon(true);
        query.start();
    }

    public void close() { worker.shutdownNow(); }
}
