/**
 * numbered setups for one player in the two-piece game
 *
 * id 0: both pieces in start, no 1 thrown yet
 * next 1953 ids: started, no capture, squares 0-60 or 80
 * last 3321 ids: captured, squares 0-80
 *
 * position index: mover setup times setup count, plus opponent setup
 */
public final class Config {

    public static final int COUNT;
    public static final int NOT_STARTED = 0;

    private static final int[] A, B;
    private static final boolean[] UNLOCKED, STARTED;
    private static final int[][][] ID = new int[2][81][81];   // started setups by unlock status and piece squares

    static {
        int n = 1;
        for (int a = 0; a <= 80; a++) {
            for (int b = a; b <= 80; b++) {
                if (lockedOk(a) && lockedOk(b)) {
                    n++;
                }
                n++;
            }
        }
        COUNT = n;
        A = new int[n];
        B = new int[n];
        UNLOCKED = new boolean[n];
        STARTED = new boolean[n];

        for (int[][] plane : ID) {
            for (int[] row : plane) {
                java.util.Arrays.fill(row, -1);
            }
        }

        int id = 0;
        A[id] = 0;
        B[id] = 0;
        UNLOCKED[id] = false;
        STARTED[id] = false;
        id++;

        for (int a = 0; a <= 80; a++) {
            for (int b = a; b <= 80; b++) {
                if (!lockedOk(a) || !lockedOk(b)) {
                    continue;
                }
                A[id] = a;
                B[id] = b;
                UNLOCKED[id] = false;
                STARTED[id] = true;
                ID[0][a][b] = id++;
            }
        }
        for (int a = 0; a <= 80; a++) {
            for (int b = a; b <= 80; b++) {
                A[id] = a;
                B[id] = b;
                UNLOCKED[id] = true;
                STARTED[id] = true;
                ID[1][a][b] = id++;
            }
        }
    }

    /** allowed squares before the first capture */
    private static boolean lockedOk(int x) {
        return x <= Board.LOOP_LAST || x == Board.CENTER;
    }



    private Config() {}





    /** setup id in either piece order, or -1 for an impossible setup */
    public static int id(int a, int b, boolean unlocked, boolean started) {
        if (a > b) {
            int stuff = a;
            a = b;
            b = stuff;
        }
        if (a < 0 || b > 80) {
            return -1;
        }
        if (!started) {
            return (a == 0 && b == 0 && !unlocked) ? NOT_STARTED : -1;
        }
        return ID[unlocked ? 1 : 0][a][b];
    }


    public static int a(int id) {
        return A[id];
    }




    public static int b(int id) {
        return B[id];
    }

    public static boolean unlocked(int id) {
        return UNLOCKED[id];
    }



    public static boolean started(int id) {
        return STARTED[id];
    }


    /** both pieces home */
    public static boolean finished(int id) {
        return A[id] == Board.CENTER;
    }





    public static int mover(GameState s) {
        return id(s.my0, s.my1, s.myUnlocked, s.myStarted);
    }

    public static int opponent(GameState s) {
        return id(s.opp0, s.opp1, s.oppUnlocked, s.oppStarted);
    }




    public static GameState state(int mover, int opp) {
        return new GameState(A[mover], B[mover], A[opp], B[opp],
                UNLOCKED[mover], UNLOCKED[opp], STARTED[mover], STARTED[opp]);
    }


    public static int index(int mover, int opp) {
        return mover * COUNT + opp;
    }



    public static int moverOf(int index) {
        return index / COUNT;
    }





    public static int oppOf(int index) {
        return index % COUNT;
    }

    /** setups without pieces from both players on the same square */
    public static boolean compatible(int mover, int opp) {
        int[] data = {A[mover], B[mover]};
        for (int x : data) {
            int t = Board.toOpponent(x);
            if (t != Board.NONE && (A[opp] == t || B[opp] == t)) {
                return false;
            }
        }
        return true;
    }




    public static String describe(int id) {
        return "[" + A[id] + "," + B[id] + "]"
                + (UNLOCKED[id] ? " unlocked" : "")
                + (STARTED[id] ? "" : " unstarted");
    }
}