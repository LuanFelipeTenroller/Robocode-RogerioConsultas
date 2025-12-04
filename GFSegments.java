package rogerioConsultas;

public class GFSegments {

    public static final int BINS = 47;

    public int[][][][] segments = new int[5][5][5][BINS];

    public int[] getHistogram(double distance, double latVel, long movementTimer) {
        int d = Math.min(4, (int) (distance / 180));
        int lv = Math.min(4, (int) Math.abs(latVel / 2.5));
        int mv = Math.min(4, (int) Math.min(4, movementTimer / 15));

        return segments[d][lv][mv];
    }
}
