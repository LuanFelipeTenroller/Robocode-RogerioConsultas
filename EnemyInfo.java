package rogerioConsultas;

import robocode.ScannedRobotEvent;
import robocode.AdvancedRobot;

public class EnemyInfo {

    final String name;

    public double x, y;
    public double distance;
    public double absBearing;
    public double heading;
    public double velocity;
    public double energy;
    public long lastSeen;
    public boolean alive = true;

    public double lateralVelocity;      
    public long timeSinceDirChange = 0; 
    public long timeSinceVelChange = 0; 

    double avgDistanceToOtherBots = 500;

    public double previousHeading = 0;
    public double deltaHeading = 0;

    private double lastVelocity = 0;
    private double lastHeading = 0;

    EnemyInfo(String name) {
        this.name = name;
    }

    // ===========================================================
    // UPDATE — o coração do EnemyInfo
    // ===========================================================
    void update(ScannedRobotEvent e, AdvancedRobot host) {

        long now = host.getTime();
        double oldVelocity = this.velocity;
        double oldHeading  = this.heading;

        this.distance = e.getDistance();
        this.heading = Math.toRadians(e.getHeading());
        this.velocity = e.getVelocity();
        this.energy = e.getEnergy();
        this.lastSeen = now;
        this.alive = true;

        // === DELTA DE GIRO (CRÍTICO PARA GUN) ===
        this.previousHeading = oldHeading;
        this.deltaHeading = robocode.util.Utils.normalRelativeAngle(
                this.heading - oldHeading
        );

        double abs = host.getHeadingRadians() + e.getBearingRadians();
        this.absBearing = abs;

        this.x = host.getX() + Math.sin(abs) * distance;
        this.y = host.getY() + Math.cos(abs) * distance;

        // ===========================================================
        // LATERAL VELOCITY (critico para segmentação GF)
        // ===========================================================
        this.lateralVelocity = velocity * Math.sin(heading - abs);

        // ===========================================================
        // Timers de movimento simplificados e eficientes
        // ===========================================================
        if (Math.abs(heading - lastHeading) > 0.15) {   // virou bruscamente
            timeSinceDirChange = 0;
        } else {
            timeSinceDirChange++;
        }

        if (Math.abs(velocity - lastVelocity) > 0.4) {
            timeSinceVelChange = 0;
        } else {
            timeSinceVelChange++;
        }

        this.lastVelocity = velocity;
        this.lastHeading = heading;
    }

    // ===========================================================
    // Getters úteis
    // ===========================================================
    public double getX() { return x; }
    public double getY() { return y; }

    public boolean isAlive() { return alive; }

    private double damageGiven = 0;

    public void recordDamageGiven(double damage) {
        this.damageGiven += damage;
    }

    public double getDamageGiven() {
        return damageGiven;
    }
}
