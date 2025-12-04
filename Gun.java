package rogerioConsultas;

import robocode.*;
import robocode.util.Utils;

import java.awt.geom.Point2D;
import java.util.*;

public class Gun {

    private final AdvancedRobot robot;
    private final EnemyInfoManager enemies;
    private final Radar radar;

    private final List<Wave> waves = new ArrayList<>();
    private final GFSegments gf = new GFSegments();

    private final Map<String, Integer> lock = new HashMap<>();
    private String currentTargetName = null;

    private int totalShots = 0;
    private int totalHits = 0;

    private static final double AIM_THRESHOLD = Math.toRadians(2.5);
    private static final int LOCK_REQUIRED = 2;

    public Gun(AdvancedRobot robot, EnemyInfoManager enemies, Radar radar) {
        this.robot = robot;
        this.enemies = enemies;
        this.radar = radar;
    }

    public void onTick() {
        updateWaves();
        aimAndFire();
    }

    public void onScannedRobot(ScannedRobotEvent e) {}

    public void onRobotDeath(RobotDeathEvent e) {
        String name = e.getName();
        enemies.remove(name);
        lock.remove(name);
        if (name.equals(currentTargetName)) {
            currentTargetName = null;
        }

        Iterator<Wave> it = waves.iterator();
        while (it.hasNext()) {
            Wave w = it.next();
            if (w.targetRef != null && name.equals(w.targetRef.name)) {
                it.remove();
            }
        }
    }

    // =====================================================================
    // Waves
    // =====================================================================
    private void updateWaves() {
        Iterator<Wave> it = waves.iterator();

        while (it.hasNext()) {
            Wave w = it.next();

            if (w.targetRef == null) {
                it.remove();
                continue;
            }

            Point2D.Double now = new Point2D.Double(w.targetRef.x, w.targetRef.y);

            if (w.checkBreak(now, robot.getTime())) {
                int idx = w.getGuessFactor(now);
                if (idx >= 0 && idx < w.histogram.length)
                    w.histogram[idx]++;

                it.remove();
            }
        }
    }

    // =====================================================================
    // Select target
    // =====================================================================
    private EnemyInfo selectTarget(Collection<EnemyInfo> pool) {
        EnemyInfo best = null;
        double bestScore = -999999;

        double myX = robot.getX();
        double myY = robot.getY();

        for (EnemyInfo e : pool) {
            double dist = Point2D.distance(myX, myY, e.x, e.y);

            double score =
                    (400 / (dist + 1)) +
                    (80 - e.energy) +
                    (20 / (robot.getTime() - e.lastSeen + 1));

            if (score > bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    // =====================================================================
    // Main logic
    // =====================================================================
    private void aimAndFire() {
        Collection<EnemyInfo> pool = enemies.alive();
        if (pool.isEmpty()) return;

        EnemyInfo target = selectTarget(pool);
        if (target == null) return;

        if (currentTargetName == null || !currentTargetName.equals(target.name)) {
            currentTargetName = target.name;
            lock.put(currentTargetName, 0);
        }
        radar.requestFocus(target.name);

        long ticksSinceScan = robot.getTime() - target.lastSeen;
        long maxAge = (robot.getOthers() >= 5) ? 30 : 60; 
        if (ticksSinceScan > maxAge) {
            return;
        }

        double power = computePower(target);
        if (power <= 0.01) {
            return;
        }
        double bulletSpeed = 20 - 3 * power;

        double latVel = target.lateralVelocity;
        int direction = latVel >= 0 ? 1 : -1;

        int distSeg = Math.max(0, Math.min(3, (int)(target.distance / 120))); 
        int velSeg  = Math.max(0, Math.min(3, (int)(Math.abs(target.velocity) / 2))); 

        double deltaHeading = target.heading - target.previousHeading;
        int turnSeg = Math.max(0, Math.min(3, (int)(Math.abs(deltaHeading) / 0.2))); 

        int[] hist = null;
        try {
            hist = gf.getHistogram(distSeg, velSeg, turnSeg);
        } catch (Exception ex) {
            hist = null;
        }

        double aim;
        if (hist == null || hist.length == 0) {
            aim = computeLinearAim(target, bulletSpeed);
        } else {
            int total = 0;
            for (int v : hist) total += v;
            if (total == 0) {
                aim = computeLinearAim(target, bulletSpeed);
            } else {
                int bestBin = findBestBin(hist);
                double guessFactor = ((bestBin * 2.0) / (hist.length - 1)) - 1;
                double maxEscape = Math.asin(Math.min(1.0, 8.0 / bulletSpeed));
                double aimOffset = guessFactor * maxEscape * direction;
                aim = target.absBearing + aimOffset;
            }
        }

        double turnGun = Utils.normalRelativeAngle(aim - robot.getGunHeadingRadians());

        robot.setTurnGunRightRadians(turnGun);

        boolean melee = robot.getOthers() >= 5;

        if (melee) {
            if (Math.abs(turnGun) < Math.toRadians(8) && robot.getGunHeat() == 0 && robot.getEnergy() > 0.2) {
                int[] usedHist = hist != null ? hist : new int[31];
                fireWave(target, power, direction, usedHist);
                robot.setFire(power);
                totalShots++;
            }
        } else {
            int l = lock.getOrDefault(target.name, 0);
            if (Math.abs(turnGun) < AIM_THRESHOLD) l++; else l = 0;
            lock.put(target.name, l);

            if (l >= LOCK_REQUIRED && robot.getGunHeat() == 0 && robot.getEnergy() > 0.2) {
                int[] usedHist = hist != null ? hist : new int[31]; 
                fireWave(target, power, direction, usedHist);
                robot.setFire(power);
                totalShots++;
            }
        }
    }

    private int findBestBin(int[] hist) {
        int best = 0;
        int bestValue = Integer.MIN_VALUE;

        for (int i = 0; i < hist.length; i++) {
            if (hist[i] > bestValue) {
                bestValue = hist[i];
                best = i;
            }
        }
        return best;
    }

    private double computeLinearAim(EnemyInfo target, double bulletSpeed) {
        double time = target.distance / bulletSpeed;

        double predictedX = target.x + Math.sin(target.heading) * target.velocity * time;
        double predictedY = target.y + Math.cos(target.heading) * target.velocity * time;

        double margin = 18; 
        double bfW = robot.getBattleFieldWidth();
        double bfH = robot.getBattleFieldHeight();

        predictedX = Math.max(margin, Math.min(bfW - margin, predictedX));
        predictedY = Math.max(margin, Math.min(bfH - margin, predictedY));

        return Math.atan2(predictedX - robot.getX(), predictedY - robot.getY());
    }

    private void fireWave(EnemyInfo target, double power, int direction, int[] hist) {
        waves.add(new Wave(
            robot.getX(),
            robot.getY(),
            target.absBearing,
            power,
            direction,
            target,
            hist,
            0,
            robot.getTime()
        ));
    }

    // =====================================================================
    // Firepower
    // =====================================================================
    private double computePower(EnemyInfo target) {
        double dist = target.distance;
        double myE = robot.getEnergy();

        double p;
        if (dist < 180)      p = 2.6;
        else if (dist < 350) p = 2.2;
        else                 p = 1.5;

        if (robot.getOthers() > 8) p = Math.min(p, 1.8);
        if (myE < 25)              p = Math.min(p, 1.2);
        if (target.energy < 6)     p = Math.min(p, 0.8);

        double hitRate = (totalShots > 20) ? (double) totalHits / totalShots : 0.5;
        boolean melee = robot.getOthers() >= 5;

        if (melee && hitRate < 0.18) {
            p = Math.min(p, 0.7);
            if (myE < 40) {
                p = Math.min(p, 0.1);
            }
        }

        if (myE < 10 && robot.getOthers() >= 2 && hitRate < 0.18) {
            return 0.0; 
        }

        return Math.max(0.0, Math.min(p, myE));
    }

    public void onBulletHit(BulletHitEvent e) {
        EnemyInfo info = enemies.get(e.getName());
        if (info != null) {
            info.recordDamageGiven(Rules.getBulletDamage(e.getBullet().getPower()));
        }
        totalHits++;
    }

    public void onBulletHitBullet(BulletHitBulletEvent e) {

    }

    public double getHitRate() {
        if (totalShots < 1) return 0.5;
        return (double) totalHits / totalShots;
    }

    public EnemyInfo getCurrentTarget() {
        return currentTargetName != null ? enemies.get(currentTargetName) : null;
    }
}
