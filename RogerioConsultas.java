package rogerioConsultas;
import robocode.*;
import java.awt.*;

public class RogerioConsultas extends AdvancedRobot {

    private Movement move;
    private Radar radar;
    private Gun gun;
    private EnemyInfoManager enemies;

    @Override
    public void run() {
        try {
            setBodyColor(Color.BLACK);
            setGunColor(Color.RED);
            setRadarColor(Color.YELLOW);

            setAdjustGunForRobotTurn(true);
            setAdjustRadarForGunTurn(true);

            enemies = new EnemyInfoManager();
            move    = new Movement(this, enemies);
            radar   = new Radar(this, enemies);
            gun     = new Gun(this, enemies, radar);
            move.setGun(gun);

            while (true) {
                try {
                    if (move != null) move.onTick();

                    if (radar != null) radar.onTick();

                    if (gun != null) gun.onTick();

                    execute();
                } catch (Exception ex) {
                    out.println("ERROR in main loop: " + ex.getMessage());
                    ex.printStackTrace(out);
                    execute();
                }
            }
        } catch (Exception e) {
            out.println("FATAL ERROR: " + e.getMessage());
            e.printStackTrace(out);
            while (true) {
                try {
                    execute();
                } catch (Exception ex) {
                    // Ignora erros secundários
                }
            }
        }
    }

    @Override
    public void onScannedRobot(ScannedRobotEvent e) {
        try {
            enemies.update(e, this);  
            radar.onScannedRobot(e);
            gun.onScannedRobot(e);
            move.onScannedRobot(e);
        } catch (Exception ex) {
            out.println("ERROR in onScannedRobot: " + ex.getMessage());
        }
    }

    @Override
    public void onRobotDeath(RobotDeathEvent e) {
        try {
            enemies.remove(e.getName());
            radar.onRobotDeath(e);
            gun.onRobotDeath(e);
            move.onRobotDeath(e);
        } catch (Exception ex) {
            out.println("ERROR in onRobotDeath: " + ex.getMessage());
        }
    }

    @Override
    public void onHitWall(HitWallEvent e) {
        try {
            move.onHitWall(e);
        } catch (Exception ex) {
            out.println("ERROR in onHitWall: " + ex.getMessage());
        }
    }

    @Override
    public void onHitRobot(HitRobotEvent e) {
        try {
            move.onHitRobot(e);
        } catch (Exception ex) {
            out.println("ERROR in onHitRobot: " + ex.getMessage());
        }
    }

    @Override
    public void onHitByBullet(HitByBulletEvent e) {
        try {
            move.onHitByBullet(e);
        } catch (Exception ex) {
            out.println("ERROR in onHitByBullet: " + ex.getMessage());
        }
    }

    @Override
    public void onBulletHit(BulletHitEvent e) {
        try {
            gun.onBulletHit(e);
        } catch (Exception ex) {
            out.println("ERROR in onBulletHit: " + ex.getMessage());
        }
    }

    @Override
    public void onBulletHitBullet(BulletHitBulletEvent e) {
        try {
            gun.onBulletHitBullet(e);
        } catch (Exception ex) {
            out.println("ERROR in onBulletHitBullet: " + ex.getMessage());
        }
    }

    @Override
    public void onDeath(DeathEvent e) {
        try {
            enemies = new EnemyInfoManager();
        } catch (Exception ex) {
            out.println("ERROR in onDeath: " + ex.getMessage());
        }
    }

    @Override
    public void onWin(WinEvent e) {
        try {
            for (int i = 0; i < 6; i++) {
                turnRight(60);
                execute();
            }
        } catch (Exception ex) {
            out.println("ERROR in onWin: " + ex.getMessage());
        }
    }
}
