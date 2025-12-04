package rogerioConsultas;

import robocode.*;
import robocode.util.Utils;
import java.awt.geom.Point2D;
import java.util.*;

class Radar {

    private final AdvancedRobot robot;
    private final EnemyInfoManager enemies;

    private static final double FULL_SWEEP = Math.PI * 2;
    private static final double WIDE_SWEEP = Math.PI / 1.3;
    private static final double MICRO_LOCK_GAIN = 3.2;

    private final Map<String, RadarScan> scans = new HashMap<>();

    private String locked = null;
    private double lastRadarHeading = 0;
    private int radarDir = 1;
    private long lastScanTime = -1;

    private String focusRequest = null;
    private long focusExpires = -1;


    Radar(AdvancedRobot robot, EnemyInfoManager enemies) {
        this.robot = robot;
        this.enemies = enemies;
        lastRadarHeading = robot.getRadarHeadingRadians();
    }

    // ======================================================================
    // TICK DO RADAR
    // ======================================================================
    void onTick() {
        long time = robot.getTime();

        if (robot.getOthers() == 0) {
            robot.setTurnRadarRightRadians(FULL_SWEEP);
            return;
        }

        repairIntegrity(time);
        chooseLockTarget(time);

        boolean haveScan = !scans.isEmpty();
        if (!haveScan) {
            locked = null;
            radarDir = (radarDir >= 0) ? 1 : -1;
            robot.setTurnRadarRightRadians(radarDir * FULL_SWEEP);
            lastRadarHeading = robot.getRadarHeadingRadians();
            return;
        }

        long sinceScan = time - lastScanTime;
        long staleLimit = (robot.getOthers() <= 2) ? 7 : 12;
        if (lastScanTime < 0 || sinceScan > staleLimit) {
            locked = null;
            radarDir = (sinceScan % 2 == 0) ? 1 : -1;
            robot.setTurnRadarRightRadians(radarDir * FULL_SWEEP);
            lastRadarHeading = robot.getRadarHeadingRadians();
            return;
        }

        if (locked == null) {
            sweepMode();
        } else {
            lockMode();
        }

        lastRadarHeading = robot.getRadarHeadingRadians();
    }

    // ======================================================================
    // EVENTO: FOI ESCANEADO
    // ======================================================================
    void onScannedRobot(ScannedRobotEvent e) {
        double abs = robot.getHeadingRadians() + e.getBearingRadians();
        double x = robot.getX() + Math.sin(abs) * e.getDistance();
        double y = robot.getY() + Math.cos(abs) * e.getDistance();

        scans.put(e.getName(), new RadarScan(robot.getTime(),
                                             new Point2D.Double(x, y)));
        lastScanTime = robot.getTime();

        // micro-lock refinado
        if (locked != null && locked.equals(e.getName())) {
            double turn = Utils.normalRelativeAngle(abs - robot.getRadarHeadingRadians());
            robot.setTurnRadarRightRadians(turn * MICRO_LOCK_GAIN);
        }
    }

    void onRobotDeath(RobotDeathEvent e) {
        scans.remove(e.getName());
        if (locked != null && locked.equals(e.getName())) {
            locked = null;
        }
        if (focusRequest != null && focusRequest.equals(e.getName())) {
            focusRequest = null;
        }
    }

    void requestFocus(String name) {
        if (name == null) return;
        if (robot.getOthers() > 4) return;
        focusRequest = name;
        focusExpires = robot.getTime() + 8;
    }

    // ======================================================================
    // ESCOLHA AUTOMÁTICA DO LOCK
    // ======================================================================
    private void chooseLockTarget(long time) {
        if (focusRequest != null && robot.getOthers() <= 4) {
            if (time <= focusExpires) {
                locked = focusRequest;
                return;
            } else {
                focusRequest = null;
            }
        }

        if (robot.getOthers() >= 4) { 
            if (locked != null && scans.containsKey(locked)) return;
            locked = null;
            return;
        }

        if (locked != null && scans.containsKey(locked)) return;

        double bestScore = Double.NEGATIVE_INFINITY;
        String best = null;

        Point2D.Double my = new Point2D.Double(robot.getX(), robot.getY());

        for (EnemyInfo e : enemies.alive()) {
            double d = my.distance(e.x, e.y);
            double score = (2000 / (d + 1)) + (150 - e.energy);

            if (score > bestScore) {
                bestScore = score;
                best = e.name;
            }
        }

        locked = best;
    }

    // ======================================================================
    // MODO SWEEP — cobre o mapa sem parar
    // ======================================================================
    private void sweepMode() {
        radarDir = (Math.random() < 0.01) ? -radarDir : radarDir;

        double turn = radarDir * WIDE_SWEEP;
        robot.setTurnRadarRightRadians(turn);
    }

    // ======================================================================
    // MODO LOCK — rastreia 1 bot com precisão
    // ======================================================================
    private void lockMode() {
        RadarScan rs = scans.get(locked);
        Point2D.Double targetPos = null;

        if (rs != null) {
            targetPos = rs.pos;
        } else {
            EnemyInfo info = enemies.get(locked);
            if (info != null && robot.getTime() - info.lastSeen <= 45) {
                targetPos = new Point2D.Double(info.x, info.y);
            }
        }

        if (targetPos == null) {
            locked = null;
            sweepMode();
            return;
        }

        long referenceTime = (rs != null) ? rs.time : getEnemyLastSeen(locked);
        long sinceScan = robot.getTime() - referenceTime;
        if (sinceScan > 7) {
            locked = null;
            sweepMode();
            return;
        }

        Point2D.Double my = new Point2D.Double(robot.getX(), robot.getY());
        double abs = absoluteBearing(my, targetPos);

        double turn = Utils.normalRelativeAngle(abs - robot.getRadarHeadingRadians());
        radarDir = turn >= 0 ? 1 : -1;

        turn += radarDir * 0.10;  
        robot.setTurnRadarRightRadians(turn);
    }

    // ======================================================================
    // REPARA LISTA DE SCANS QUANDO ALGO DESALINHA
    // ======================================================================
    private void repairIntegrity(long time) {
        int alive = robot.getOthers();

        if (alive == 0) return;

        if (scans.size() != alive) {
            if (time % 18 == 0) {
                scans.clear();
                locked = null;
            }
        }

        scans.entrySet().removeIf(e -> time - e.getValue().time > 20);
    }

    // ======================================================================
    // FUNÇÕES
    // ======================================================================
    private double absoluteBearing(Point2D.Double a, Point2D.Double b) {
        return Math.atan2(b.x - a.x, b.y - a.y);
    }

    private long getEnemyLastSeen(String name) {
        EnemyInfo info = enemies.get(name);
        return info != null ? info.lastSeen : Long.MAX_VALUE;
    }

    // ======================================================================
    // CLASSE DE SCAN
    // ======================================================================
    private static class RadarScan {
        final long time;
        final Point2D.Double pos;

        RadarScan(long t, Point2D.Double p) {
            this.time = t;
            this.pos = p;
        }
    }
}
