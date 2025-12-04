package rogerioConsultas;

import robocode.AdvancedRobot;
import robocode.ScannedRobotEvent;

import java.awt.geom.Point2D;
import java.util.*;

class EnemyInfoManager {

    private final Map<String, EnemyInfo> enemies = new HashMap<>();

    // ================================
    // UPDATE DO INIMIGO
    // ================================
    void update(ScannedRobotEvent e, AdvancedRobot host) {
        EnemyInfo info = enemies.get(e.getName());
        if (info == null) {
            info = new EnemyInfo(e.getName());
            enemies.put(e.getName(), info);
        }
        info.update(e, host);
    }

    // ================================
    // REMOVER INIMIGO MORTO
    // ================================
    void remove(String name) {
        EnemyInfo info = enemies.get(name);
        if (info != null) {
            info.alive = false;
        }
        enemies.remove(name);
    }

    // ================================
    // LISTAGENS
    // ================================
    Collection<EnemyInfo> all() {
        return enemies.values();
    }

    Collection<EnemyInfo> alive() {
        List<EnemyInfo> list = new ArrayList<>(enemies.size());
        for (EnemyInfo e : enemies.values()) {
            if (e.alive) {
                list.add(e);
            }
        }
        return list;
    }

    EnemyInfo get(String name) {
        return enemies.get(name);
    }

    // ================================
    // CONSULTAS IMPORTANTES
    // ================================
    EnemyInfo getClosest(Point2D.Double myLoc) {
        EnemyInfo best = null;
        double bestDist = Double.POSITIVE_INFINITY;

        for (EnemyInfo en : enemies.values()) {
            if (!en.alive) continue;
            double dx = en.x - myLoc.x;
            double dy = en.y - myLoc.y;
            double d = dx * dx + dy * dy;
            if (d < bestDist) {
                bestDist = d;
                best = en;
            }
        }
        return best;
    }

    double minDistance() {
        double m = Double.POSITIVE_INFINITY;
        for (EnemyInfo e : enemies.values()) {
            if (!e.alive) continue;
            m = Math.min(m, e.distance);
        }
        return m;
    }

    double averageEnergy() {
        double sum = 0;
        int count = 0;
        for (EnemyInfo e : enemies.values()) {
            if (e.alive) {
                sum += e.energy;
                count++;
            }
        }
        return count > 0 ? sum / count : 0;
    }

    void updateBotDistances() {
        Collection<EnemyInfo> al = alive();
        int n = al.size();

        if (n < 2) {
            for (EnemyInfo e : al) {
                e.avgDistanceToOtherBots = 500;
            }
            return;
        }

        for (EnemyInfo a : al) {
            double sum = 0;
            int c = 0;

            for (EnemyInfo b : al) {
                if (a == b) continue;
                if (c >= 6) break;

                double dx = a.x - b.x;
                double dy = a.y - b.y;
                sum += Math.hypot(dx, dy);
                c++;
            }

            a.avgDistanceToOtherBots = c > 0 ? (sum / c) : 500;
        }
    }
}
