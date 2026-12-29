package com.mrtgames.core.entities.player;

import java.io.DataOutput;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Копия кинематики для изображения своего корабля. Не участвует в столкновениях. */
public final class FlightPrediction {
    public static final int BYTES=24;
    private static final double STEP=1.0/60;
    private final ShipFlight flight=new ShipFlight();
    private double age, remainder, correctionX, correctionY;
    private boolean valid;
    private int lastTick;

    public static void write(DataOutput out,Player pilot) throws IOException {
        pilot.flight.writeMotion(pilot,out);
    }

    public void reset() { valid=false; remainder=0; correctionX=correctionY=0; }
    public double x() { return flight.x+correctionX; }
    public double y() { return flight.y+correctionY; }
    public double angle() { return flight.headingDegrees; }

    public void update(ByteBuffer data,int tick,double px,double py,double heading,
                       int keys,double aimX,double aimY,double dt) {
        double vx=data.getFloat(), vy=data.getFloat(), thrust=data.getFloat(), cap=data.getFloat();
        double drag=data.getFloat();
        int margin=data.getShort()&65535;
        double lateral=data.get()!=0?1.25:1;
        boolean driveFault=data.get()!=0;
        int horizontal=((keys>>3)&1)-((keys>>1)&1);
        int vertical=((keys>>2)&1)-(keys&1);
        flight.worldRelative=(keys&32)!=0;
        if (!valid || lastTick!=tick) {
            double oldX=x(), oldY=y();
            boolean snap=!valid || tick<lastTick || age>.35 || tick-lastTick>21;
            flight.x=px;
            flight.y=py;
            flight.headingDegrees=heading;
            flight.velocity(vx,vy);
            // Короткое упреждение до следующей пары сетевых обновлений.
            if (!snap) for (int i=0;i<4;i++)
                step(horizontal,vertical,lateral,thrust,cap,drag,driveFault,margin,aimX,aimY);
            correctionX=snap?0:oldX-flight.x;
            correctionY=snap?0:oldY-flight.y;
            age=0;
            lastTick=tick;
            valid=true;
        }
        // При обрыве связи не даём кораблю улететь далеко от подтверждённой позиции.
        remainder+=Math.min(dt,Math.max(0,.15-age));
        age+=dt;
        while (remainder>=STEP) {
            step(horizontal,vertical,lateral,thrust,cap,drag,driveFault,margin,aimX,aimY);
            remainder-=STEP;
        }
        double decay=Math.exp(-dt*14);
        correctionX*=decay;
        correctionY*=decay;
        correctionX=Math.max(margin-flight.x,Math.min(com.mrtgames.core.coop.GamePanel.fieldWidth()-margin-flight.x,correctionX));
        correctionY=Math.max(margin-flight.y,Math.min(com.mrtgames.core.coop.GamePanel.HEIGHT-margin-flight.y,correctionY));
        flight.headingDegrees=flight.bearing(aimX-correctionX,aimY-correctionY);
    }

    private void step(int h,int v,double lateral,double thrust,double cap,double drag,
                      boolean driveFault,int margin,double aimX,double aimY) {
        flight.headingDegrees=flight.bearing(aimX,aimY);
        if (h==0 && v==0) {
            flight.coast(drag);
            if (driveFault) flight.limitSpeed(cap);
        } else {
            flight.accelerate(h,v,h*lateral,thrust);
            flight.limitSpeed(cap);
        }
        flight.updatePosition(margin);
    }
}
