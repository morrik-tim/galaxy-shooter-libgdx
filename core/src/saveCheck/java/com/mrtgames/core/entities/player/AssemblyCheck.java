package com.mrtgames.core.entities.player;

import com.mrtgames.core.entities.enemy.EnemySprites;
import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.main.GameMode;
import com.mrtgames.core.spawning.ShipSpec;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;

/** Контрольный лист собирается тем же кодом, который подготавливает спрайты для GPU. */
public final class AssemblyCheck {
    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static int hash(BufferedImage image) {
        return Arrays.hashCode(image.getRGB(0,0,128,128,null,0,128));
    }

    public static void main(String[] args) throws Exception {
        var player = new Player();
        var ship = player.progress();
        var initial = PlayerArt.sprite(player,false,0);
        check(initial == PlayerArt.sprite(player,false,0),"Повторная сборка");
        check(hash(initial)!=hash(PlayerArt.sprite(player,true,0)),"Индикация попадания");
        check(hash(initial)!=hash(PlayerArt.sprite(player,false,4)),"Повреждения");
        for (var system : ShipProgress.SYSTEMS) {
            var levels = new Integer[]{1,1,1,1,1,1};
            levels[system.ordinal()]++;
            ship.restore(GameMode.NORMAL,new ShipProgress.Snapshot(List.of(levels),0,100,false));
            check(hash(initial)!=hash(PlayerArt.sprite(player,false,0)),system.name());
        }
        player.resetForNewRun(GameMode.NORMAL);
        check(initial == PlayerArt.sprite(player,false,0),"Повторное использование корпуса");
        player.takeDamage();
        check(hash(initial)!=hash(PlayerArt.sprite(player,false,0)),"Расход брони");
        player.resetForNewRun(GameMode.NORMAL);
        ship.earn(7000,42);
        check(ship.ready(),"Порог эволюции");
        var before = ship.snapshot();
        var choice = ship.evolution().choices(42).get(0);
        var preview = PlayerDesign.preview(player,GameMode.NORMAL,choice,42);
        check(before.equals(ship.snapshot()),"Предпросмотр изменил забег");
        player.evolve(choice,42);
        check(preview.equals(PlayerDesign.of(ship,player.getArmor(),player.getPowerLevel())),"Модель после выбора");

        var sheet = new BufferedImage(768,640,BufferedImage.TYPE_INT_RGB);
        var g=sheet.createGraphics();
        g.setColor(new Color(0x051224));
        g.fillRect(0,0,768,640);
        g.drawImage(initial,0,0,null);
        var max=List.of(10,5,5,5,10,5);
        for (int i=0;i<11;i++) {
            var history=i==0 ? List.<Evolution.Hull>of() : List.of(Evolution.Hull.values()[i-1]);
            player.restoreFromCheckpoint(new ShipProgress.Snapshot(max,0,100,false,history),
                    0,0,0,3,GameMode.NORMAL,-1,4);
            var model=PlayerArt.sprite(player,false,0);
            g.drawImage(model,(i+1)%6*128,(i+1)/6*128,null);
        }
        for (int i=0;i<15;i++) {
            var role=ShipSpec.Role.values()[i%12];
            var boss=i<12 ? ShipSpec.Boss.NONE : ShipSpec.Boss.values()[i-11];
            var spec=new ShipSpec(role,i%3+1,ShipSpec.Rarity.COMMON,Set.of(),boss,0,i);
            EnemySprites.drawPreview(g,spec,i%6*128+64,320+i/6*128,112);
        }
        for (int i=0;i<3;i++) g.drawImage(PlayerArt.sprite(player,i==2,2+i),384+128*i,512,null);
        g.dispose();
        ImageIO.write(sheet,"png",new File("ships.png"));
        System.out.println("Ship assembly checks passed");
    }
}
