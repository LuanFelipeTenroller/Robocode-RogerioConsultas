package rogerioConsultas;

import java.awt.geom.Point2D;

public class Wave {

    public double startX, startY;
    public double firePower;
    public double bulletSpeed;
    public long fireTime;

    public double enemyStartX, enemyStartY;
    public double absBearing;
    public int direction;

    public EnemyInfo targetRef;
    public int[] histogram; 
    public int segmentIndex;

    public Wave(double startX, double startY,
                double absBearing,
                double firePower,
                int direction,
                EnemyInfo ref,
                int[] hist,
                int segmentIndex,
                long fireTime)
    {
        this.startX = startX;
        this.startY = startY;
        this.absBearing = absBearing;

        this.firePower = firePower;
        this.bulletSpeed = 20 - firePower * 3;
        this.fireTime = fireTime;

        this.targetRef = ref;
        this.enemyStartX = ref.x;
        this.enemyStartY = ref.y;

        this.histogram = hist;
        this.segmentIndex = segmentIndex;
        this.direction = direction;
    }

    public boolean checkBreak(Point2D.Double now, long time) {
        double traveled = (time - fireTime) * bulletSpeed;
        double dist = now.distance(startX, startY);
        return dist >= traveled - bulletSpeed; // acerto
    }

    public int getGuessFactor(Point2D.Double hitLocation) {
        double offset = robocode.util.Utils.normalRelativeAngle(
                Math.atan2(hitLocation.x - startX, hitLocation.y - startY) - absBearing
        );
        double maxEscape = Math.asin(8.0 / bulletSpeed);

        double gf = offset / maxEscape;
        gf = Math.max(-1, Math.min(1, gf));

        return (int) ((gf + 1) * (histogram.length - 1) / 2);
    }
}
