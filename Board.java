/**
 * board geometry from table 1
 * loop from 60 to 14 before the first capture
 * path from 60 to 61 toward home after capturing
 */
public final class Board {

    public static final int START = 0;
    public static final int CENTER = 80;
    public static final int LOOP_FIRST = 14;
    public static final int LOOP_LAST = 60;
    public static final int LOOP_LENGTH = LOOP_LAST - LOOP_FIRST + 1;   // 47 squares

    public static final int NONE = -1;

    private Board() {}



    /** hill squares: 1, 7, 13, through 79 */
    public static boolean isHill(int x) {
        return x >= 1 && x <= CENTER && x % 6 == 1;
    }

    /** squares reachable by both players */
    public static boolean isShared(int x) {
        return (x >= 7 && x <= 60) || (x >= 62 && x <= 67);
    }





    /** squares with possible captures */
    public static boolean isCapturable(int x) {
        return isShared(x) && !isHill(x);
    }


    /** opponent's number for my square, or none for squares they cannot reach */
    public static int toOpponent(int x) {
        if (x >= 7 && x <= 13) {
            return x;   // shared column
        }
        if (x >= 14 && x <= 60) {
            return 74 - x;   // loop
        }
        if (x >= 62 && x <= 67) {
            return x;   // shared squares
        }
        return NONE;
    }




    /** landing square after k steps from squares 1-79, or none for an impossible move */
    public static int destination(int from, int k, boolean unlocked) {
        if (from < 1 || from >= CENTER || k < 1) {
            return NONE;
        }
        int to = from + k;
        if (!unlocked && from <= LOOP_LAST && to > LOOP_LAST) {
            return to - LOOP_LENGTH;
        }
        if (to > CENTER) {
            return NONE;   // exact count needed for home
        }
        return to;
    }



    /** board map, one row per square */
    public static void main(String[] args) {
        System.out.println("square  hill  shared  capture  opp");
        for (int x = 1; x <= CENTER; x++) {
            int data = toOpponent(x);
            System.out.printf("%5d   %-5s %-7s %-8s %s%n",
                    x, isHill(x) ? "yes" : "", isShared(x) ? "yes" : "",
                    isCapturable(x) ? "yes" : "", data == NONE ? "-" : String.valueOf(data));
        }
    }
}