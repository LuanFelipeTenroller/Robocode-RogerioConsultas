package rogerioConsultas;

import robocode.*;
import robocode.util.Utils;

import java.awt.geom.Point2D;
import java.util.*;

public class Movement {

    private static final int NUM_SLICES = 46;
    private static final double MOVE_DISTANCE = 150;
    private static final double WALL_MARGIN = 28;
    private static final double CENTER_MARGIN = 170;
    private static final int RECENT_LOCATIONS = 18;

    private final AdvancedRobot robot;
    private final EnemyInfoManager enemies;
    private Gun gun;

    private final LinkedList<Point2D.Double> recentLocations = new LinkedList<>();
    private final List<Wave> waves = new ArrayList<>();

    private Destination currentDestination;
    private long lastUpdateTime = -1;
    private int duelOrbitDir = 1;

    public Movement(AdvancedRobot robot, EnemyInfoManager enemies) {
        this.robot = robot;
        this.enemies = enemies;
        Point2D.Double start = new Point2D.Double(robot.getX(), robot.getY());
        this.currentDestination = new Destination(start, 0);
    }

    public void setGun(Gun gun) {
        this.gun = gun;
    }

    // =========================================================================
    // MODO DUELO (<= 2 inimigos) — aproxima e orbita o alvo
    // =========================================================================
    private void duelMode(Point2D.Double myLoc, Collection<EnemyInfo> alive) {
        EnemyInfo target = null;
        if (gun != null) {
            target = gun.getCurrentTarget();
        }
        if (target == null || !target.alive) {
            target = enemies.getClosest(myLoc);
        }
        if (target == null) return;

        Point2D.Double enemyPos = new Point2D.Double(target.x, target.y);
        double desiredRadius = 220;

        if (Math.random() < 0.02) duelOrbitDir *= -1;

        double bearingFromEnemy = absoluteBearing(enemyPos, myLoc);
        double angleAround = bearingFromEnemy + duelOrbitDir * (Math.PI / 2);
        double radius = desiredRadius;

        double currentDist = myLoc.distance(enemyPos);
        if (currentDist > desiredRadius + 60) {
            radius = Math.min(currentDist - 40, desiredRadius + 40);
            angleAround = bearingFromEnemy; 
        } else if (currentDist < 140) {
            radius = desiredRadius;
            angleAround = bearingFromEnemy + Math.PI;
        }

        Point2D.Double dest = project(enemyPos, angleAround, radius);
        dest.x = clamp(dest.x, WALL_MARGIN, robot.getBattleFieldWidth() - WALL_MARGIN);
        dest.y = clamp(dest.y, WALL_MARGIN, robot.getBattleFieldHeight() - WALL_MARGIN);

        if (wouldHitWall(dest)) {
            duelOrbitDir *= -1;
            angleAround = bearingFromEnemy + duelOrbitDir * (Math.PI / 2);
            dest = project(enemyPos, angleAround, desiredRadius);
            dest.x = clamp(dest.x, WALL_MARGIN, robot.getBattleFieldWidth() - WALL_MARGIN);
            dest.y = clamp(dest.y, WALL_MARGIN, robot.getBattleFieldHeight() - WALL_MARGIN);
        }

        goTo(myLoc, dest);
    }

    // =========================================================================
    // TICK PRINCIPAL
    // =========================================================================
    public void onTick() {
        Collection<EnemyInfo> alive = enemies.alive();
        if (alive.isEmpty()) return;

        long time = robot.getTime();
        Point2D.Double myLoc = new Point2D.Double(robot.getX(), robot.getY());

        updateWaves(time, myLoc);
        updateRecentLocations(time, myLoc);

        if (alive.size() <= 2) {
            duelMode(myLoc, alive);
        } else {
            List<Destination> dests = generateDestinations(myLoc, alive);
            Destination safest = selectSafest(myLoc, dests);
            if (safest == null) safest = fallbackDestination(myLoc);

            currentDestination = safest;
            goTo(myLoc, safest.point);
        }
    }

    // =========================================================================
    // ROBÔ FOI ESCANEADO — VELOCIDADE DINÂMICA
    // =========================================================================
    public void onScannedRobot(ScannedRobotEvent e) {
        if (e.getEnergy() < enemies.get(e.getName()).energy) {
            double drop = enemies.get(e.getName()).energy - e.getEnergy();
            if (drop > 0.1 && drop < 3.1) {
                double bulletSpeed = Rules.getBulletSpeed(drop);
                waves.add(new Wave(robot.getX(), robot.getY(), bulletSpeed, robot.getTime()));
            }
        }

        if (robot.getOthers() > 5 && e.getDistance() < 240) {
            robot.setMaxVelocity(6.2);
        } else {
            robot.setMaxVelocity(8);
        }
    }

    public void onHitWall(HitWallEvent e) {
        robot.setBack(80);
        robot.setTurnRight(90);
    }

    public void onHitRobot(HitRobotEvent e) {
        robot.setTurnRight(50);
        if (Math.abs(e.getBearing()) < 80) robot.setBack(90);
        else robot.setAhead(90);
    }

    public void onHitByBullet(HitByBulletEvent e) {
        double dir = (Math.random() < .5) ? -1 : 1;
        robot.setTurnRight(60 * dir);
        robot.setAhead(160);
    }

    // =========================================================================
    // RECENTES — EVITA STATIONARY TRAPS
    // =========================================================================
    private void updateRecentLocations(long time, Point2D.Double myLoc) {
        if (time == lastUpdateTime) return;
        lastUpdateTime = time;

        recentLocations.addFirst(new Point2D.Double(myLoc.x, myLoc.y));
        while (recentLocations.size() > RECENT_LOCATIONS)
            recentLocations.removeLast();
    }

    // =========================================================================
    // WAVES — DESVIO SIMPLES
    // =========================================================================
    private void updateWaves(long time, Point2D.Double myLoc) {
        waves.removeIf(w -> w.distanceTraveled(time) >
                myLoc.distance(w.origin) + 80);
    }

    private double waveDanger(Point2D.Double point, long time) {
        double danger = 0;
        for (Wave w : waves) {
            double dist = point.distance(w.origin);
            double tDist = w.distanceTraveled(time);
            double diff = Math.abs(dist - tDist);
            danger += Math.max(0, 180 - diff); 
        }
        return danger * 0.02;
    }

    // =========================================================================
    // DESTINOS DO MRM
    // =========================================================================
    private List<Destination> generateDestinations(Point2D.Double myLoc,
                                                   Collection<EnemyInfo> alive) {
        List<Destination> list = new ArrayList<>();
        double w = robot.getBattleFieldWidth();
        double h = robot.getBattleFieldHeight();

        for (int i = 0; i < NUM_SLICES; i++) {
            double ang = (2 * Math.PI / NUM_SLICES) * i;
            Point2D.Double p = project(myLoc, ang, MOVE_DISTANCE);

            p.x = clamp(p.x, WALL_MARGIN, w - WALL_MARGIN);
            p.y = clamp(p.y, WALL_MARGIN, h - WALL_MARGIN);

            double r = evaluateRisk(p, alive);
            list.add(new Destination(p, r));
        }

        if (currentDestination != null) {
            double old = evaluateRisk(currentDestination.point, alive) * 0.85;
            list.add(new Destination(currentDestination.point, old));
        }

        return list;
    }

    // =========================================================================
    // FUNÇÃO DE RISCO COMPLETA
    // =========================================================================
    private double evaluateRisk(Point2D.Double p, Collection<EnemyInfo> alive) {
        double risk = 0;
        double myEnergy = robot.getEnergy();

        for (EnemyInfo e : alive) {
            double dx = p.x - e.x;
            double dy = p.y - e.y;
            double dst = Math.sqrt(dx*dx + dy*dy) + 1;

            risk += (e.energy / Math.max(1, myEnergy)) * (300 / dst);
        }

        double wallD = distanceToWall(p);
        if (wallD < 50) risk += (60 - wallD) * 4;

        if (robot.getOthers() >= 6 && isNearCenter(p))
            risk += 10;

        risk += clusterRisk(p, alive);

        risk += waveDanger(p, robot.getTime());

        Point2D.Double ag = computeAntiGravity(p, alive);
        risk -= Math.sqrt(ag.x * ag.x + ag.y * ag.y) * 0.004;

        for (Point2D.Double recent : recentLocations) {
            double d = p.distance(recent);
            if (d < 50) risk += (50 - d) * 0.5;
        }

        if (gun != null) {
            EnemyInfo focus = gun.getCurrentTarget();
            double hitRate = gun.getHitRate();
            if (focus != null && focus.alive && hitRate < 0.22) {
                double dist = p.distance(focus.x, focus.y);
                double desired = 240;
                if (dist > desired) {
                    risk -= Math.min(100, dist - desired) * 0.05; 
                } else if (dist < 160) {
                    risk += (160 - dist) * 0.09; 
                }
            }
        }

        return risk;
    }

    // =========================================================================
    // CLUSTER RISK — CAMPO DE DENSIDADE
    // =========================================================================
    private double clusterRisk(Point2D.Double p, Collection<EnemyInfo> alive) {
        double r = 0;
        for (EnemyInfo e : alive) {
            double d = p.distance(e.x, e.y);
            if (d < 240) r += (240 - d) * 0.015;
        }
        return r;
    }

    public void onRobotDeath(RobotDeathEvent e) {
        onRobotDeath(); 
    }

    public void onRobotDeath() {
    }

    // =========================================================================
    // ANTI-GRAVITY COMPLETO
    // =========================================================================
    private Point2D.Double computeAntiGravity(Point2D.Double myLoc,
                                              Collection<EnemyInfo> alive) {
        double fx = 0, fy = 0;

        for (EnemyInfo e : alive) {
            double dx = myLoc.x - e.x;
            double dy = myLoc.y - e.y;
            double d2 = dx*dx + dy*dy + 1;
            double d = Math.sqrt(d2);

            double force = (1400 + e.energy * 9) / d2;

            fx += (dx / d) * force;
            fy += (dy / d) * force;
        }

        double cx = robot.getBattleFieldWidth() / 2;
        double cy = robot.getBattleFieldHeight() / 2;

        double dcx = myLoc.x - cx;
        double dcy = myLoc.y - cy;
        double d2c = dcx*dcx + dcy*dcy + 1;
        double fC = (robot.getOthers() > 6 ? 3500 : 1100) / d2c;

        fx += (dcx / Math.sqrt(d2c)) * fC;
        fy += (dcy / Math.sqrt(d2c)) * fC;

        return new Point2D.Double(fx, fy);
    }

    // =========================================================================
    // SELEÇÃO DO DESTINO MAIS SEGURO
    // =========================================================================
    private Destination selectSafest(Point2D.Double myLoc, List<Destination> list) {
        Destination best = null;
        double low = Double.POSITIVE_INFINITY;

        for (Destination d : list) {
            if (!wouldHitWall(d.point) && d.risk < low) {
                low = d.risk;
                best = d;
            }
        }
        return best;
    }

    // =========================================================================
    // FALLBACK
    // =========================================================================
    private Destination fallbackDestination(Point2D.Double myLoc) {
        double ang = Utils.normalAbsoluteAngle(robot.getHeadingRadians() + Math.PI / 2);
        Point2D.Double p = project(myLoc, ang, MOVE_DISTANCE);

        p.x = clamp(p.x, WALL_MARGIN, robot.getBattleFieldWidth() - WALL_MARGIN);
        p.y = clamp(p.y, WALL_MARGIN, robot.getBattleFieldHeight() - WALL_MARGIN);

        return new Destination(p, 0);
    }

    // =========================================================================
    // MOVIMENTAÇÃO
    // =========================================================================
    private void goTo(Point2D.Double src, Point2D.Double dest) {
        double ang = absoluteBearing(src, dest);
        double turn = Utils.normalRelativeAngle(ang - robot.getHeadingRadians());
        double dir = 1;

        if (Math.abs(turn) > Math.PI/2) {
            turn = Utils.normalRelativeAngle(turn + Math.PI);
            dir = -1;
        }

        robot.setTurnRightRadians(turn);
        robot.setAhead(dest.distance(src) * dir);
    }

    // =========================================================================
    // FUNÇÕES AUXILIARES
    // =========================================================================
    private boolean wouldHitWall(Point2D.Double p) {
        double w = robot.getBattleFieldWidth();
        double h = robot.getBattleFieldHeight();
        return (p.x < WALL_MARGIN || p.x > w - WALL_MARGIN ||
                p.y < WALL_MARGIN || p.y > h - WALL_MARGIN);
    }

    private double distanceToWall(Point2D.Double p) {
        double w = robot.getBattleFieldWidth();
        double h = robot.getBattleFieldHeight();
        return Math.min(Math.min(p.x, w - p.x), Math.min(p.y, h - p.y));
    }

    private boolean isNearCenter(Point2D.Double p) {
        double w = robot.getBattleFieldWidth();
        double h = robot.getBattleFieldHeight();
        return p.x > CENTER_MARGIN && p.x < w - CENTER_MARGIN &&
               p.y > CENTER_MARGIN && p.y < h - CENTER_MARGIN;
    }

    private Point2D.Double project(Point2D.Double o, double a, double dist) {
        return new Point2D.Double(o.x + Math.sin(a) * dist,
                                  o.y + Math.cos(a) * dist);
    }

    private double absoluteBearing(Point2D.Double a, Point2D.Double b) {
        return Math.atan2(b.x - a.x, b.y - a.y);
    }

    private double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    // =========================================================================
    // CLASSES INTERNAS
    // =========================================================================
    private static class Destination {
        final Point2D.Double point;
        final double risk;
        Destination(Point2D.Double p, double r) {this.point = p; this.risk = r;}
    }

    private static class Wave {
        final Point2D.Double origin;
        final double speed;
        final long startTime;
        Wave(double x, double y, double speed, long time) {
            this.origin = new Point2D.Double(x, y);
            this.speed = speed;
            this.startTime = time;
        }
        double distanceTraveled(long time) { return (time - startTime) * speed; }
    }
}
