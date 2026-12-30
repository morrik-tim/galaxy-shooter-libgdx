package com.mrtgames.core.entities.enemy;

import com.mrtgames.core.spawning.ShipSpec.Role;
import java.util.List;

/** Локальные решения отряда. При равных условиях сохраняем порядок появления на поле. */
final class SquadTactics {
    private SquadTactics() {}

    static double distanceSquared(Enemy a, Enemy b) {
        double dx = a.getX() - b.getX(), dy = a.getY() - b.getY();
        return dx * dx + dy * dy;
    }

    /** Перехватчики заходят поочерёдно с двух сторон даже при одинаковой чётности ключей. */
    static int flank(Enemy self, List<Enemy> fleet) {
        int side = 0;
        for (int i = 0; i < fleet.size(); i++) {
            Enemy other = fleet.get(i);
            if (!other.inFormation() || other.spec().role() != Role.INTERCEPTOR
                    || other.rivalLevel() > 0 || other.boss() != null) continue;
            side = side == 0 ? ((other.spec().seed() & 1) == 0 ? 1 : -1) : -side;
            if (other == self) return side;
        }
        return 1;
    }

    /** Дистанционные роли сближаются, отходят или смещаются поперёк линии прицела. */
    static double standoff(Enemy self, int px, int py, int distance) {
        double dx = px - self.getX(), dy = py - self.getY();
        double bearing = Math.atan2(dy, dx);
        double range = Math.hypot(dx, dy);
        double side = (self.spec().seed() & 1) == 0 ? 1 : -1;
        if (range > distance + 25) return bearing;
        if (range < distance - 25) return bearing + side * Math.PI * .83;
        return bearing + side * Math.PI / 2;
    }

    static Enemy partner(Enemy self, List<Enemy> fleet) {
        boolean retreat = self.integrity() < 1.0 / 3;
        Enemy best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < fleet.size(); i++) {
            Enemy other = fleet.get(i);
            if (other == self || !other.inFormation()) continue;
            double distance = distanceSquared(self, other);
            if (distance > 240 * 240) continue;
            Role role = other.spec().role();
            boolean cover = role == Role.TANK || role == Role.GUARDIAN || other.boss() != null;
            double score;
            if (retreat) {
                if (!cover || other.integrity() < .5) continue;
                score = other.integrity();
            } else {
                if (role == self.spec().role()) continue;
                double priority = other.boss() != null || other.rivalLevel() > 0 ? 2 :
                        role == Role.SNIPER || role == Role.CARRIER || role == Role.SUPPRESSOR ? 1 : 0;
                if (self.spec().role() == Role.TANK && role != Role.SNIPER
                        && role != Role.CARRIER && role != Role.SUPPORT) continue;
                score = switch (self.spec().role()) {
                    case TANK -> 2 - other.integrity();
                    case SUPPORT -> 5 * (1 - other.integrity()) + priority * .25;
                    case ENGINEER -> (other.armored() ? 0 : 4) + priority + (distance <= 105 * 105 ? 1 : 0);
                    case GUARDIAN -> priority + (1 - other.integrity());
                    default -> 0;
                };
            }
            score -= distance / (240 * 240);
            if (score > bestScore) {
                best = other;
                bestScore = score;
            }
        }
        return best;
    }

    /** Щитоносец выходит на линию огня. Ремонтники занимают разные стороны за союзником. */
    static double heading(Enemy self, Enemy ally, int px, int py) {
        double angle = Math.atan2(py - ally.getY(), px - ally.getX());
        boolean retreat = self.integrity() < 1.0 / 3;
        double forward = retreat ? -75 : switch (self.spec().role()) {
            case TANK -> 75;
            case GUARDIAN -> 45;
            default -> -55;
        };
        double side = retreat ? 0 : switch (self.spec().role()) {
            case ENGINEER -> 32;
            case SUPPORT -> -32;
            default -> 0;
        };
        double c = Math.cos(angle), s = Math.sin(angle);
        return Math.atan2(ally.getY() + forward * s + side * c - self.getY(),
                ally.getX() + forward * c - side * s - self.getX());
    }
}
