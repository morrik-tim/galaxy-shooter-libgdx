package com.mrtgames.core.save;

import com.mrtgames.core.coop.GameMode;
import java.nio.file.*;
import java.util.UUID;

public final class PilotCareerCheck {
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("career-check");
        Path file=dir.resolve("career.properties");
        String pilot=UUID.randomUUID().toString(), run=UUID.randomUUID().toString();
        try {
            var career=new PilotCareer(file,pilot);
            var result=new PilotCareer.Result(run,"experimental",GameMode.NORMAL,2,120,7,1,2,3,10,7200);
            if (!career.record(result) || career.record(result)) throw new AssertionError("Duplicate result");
            if(CareerRating.points(result)!=92 || CareerRating.rank(249)!=0 || CareerRating.rank(250)!=1
                    || CareerRating.rank(10000)!=4 || CareerRating.toNextRank(249)!=1
                    || CareerRating.toNextRank(10000)!=0)
                throw new AssertionError("Career formula/rank boundaries");
            var shortRun=new PilotCareer.Result(UUID.randomUUID().toString(),"experimental",GameMode.NORMAL,1,0,10,0,0,0,1,3600);
            if(CareerRating.points(shortRun)!=5) throw new AssertionError("Participation multiplier");
            var idle=new PilotCareer.Result(UUID.randomUUID().toString(),"experimental",GameMode.HARDCORE,1,0,0,0,0,0,1,72000);
            if(CareerRating.points(idle)!=0) throw new AssertionError("Idle time awarded points");
            String solo=career.soloId(42);
            career.checkpoint(solo,3,9000,false);
            career.checkpoint(solo,4,12000,true);
            var loaded=new PilotCareer(file,pilot);
            if (!solo.equals(loaded.soloId(42)) || loaded.checkpointTicks(solo,3)!=9000
                    || loaded.checkpointTicks(solo,4)!=12000 || !loaded.practice(solo)
                    || loaded.checkpointTicks(loaded.soloId(43),3)!=0)
                throw new AssertionError("Solo checkpoint identity/time/practice persistence");
            if (loaded.record(result)) throw new AssertionError("Duplicate after restart");
            var totals=loaded.totals("experimental",GameMode.NORMAL,true);
            if (totals.runs()!=1 || totals.rescues()!=3 || totals.ticks()!=7200 || totals.score()!=120)
                throw new AssertionError("Totals");
            double[] radar=CareerRating.radar(totals,true);
            if(radar.length!=6 || radar[2]!=1 || !Double.isNaN(CareerRating.radar(totals,false)[2]))
                throw new AssertionError("Radar scope and normalization");
            if (loaded.totals("stable",GameMode.NORMAL,true).runs()!=0
                    || loaded.totals("experimental",GameMode.EASY,true).runs()!=0
                    || loaded.totals("experimental",GameMode.NORMAL,false).runs()!=0)
                throw new AssertionError("Scope isolation");
            try { new PilotCareer(file,UUID.randomUUID().toString()).record(result); throw new AssertionError("Foreign profile"); }
            catch (java.io.IOException expected) { }
            System.out.println("Career persistence, duplicate suppression, profile/channel/mode/team isolation passed");
        } finally { Files.deleteIfExists(file); Files.deleteIfExists(dir); }
    }
}
