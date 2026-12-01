import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * precomputed moves without an opponent in the way
 *
 * possible end setups and landing squares for each setup and run
 * landing squares from all throw orders, including those ruled out by maximum play
 *
 * exact stored results when no opponent piece occupies a landing square
 * full turn search otherwise, for possible captures or blocked hills
 */
public final class OwnMoves {

    private final List<Dice.Run> runs;
    private final int[][][] results;   // [setup][run] -> possible end setups
    private final long[][] maskLo;     // landing squares 0-63, bit x for square x
    private final long[][] maskHi;     // landing squares 64-80, bit x-64 for square x

    public OwnMoves(List<Dice.Run> runs) {
        this(runs, c -> true);
    }



    /** table for included setups only, other entries empty */
    public OwnMoves(List<Dice.Run> runs, java.util.function.IntPredicate include) {
        this.runs = runs;
        int n = Config.COUNT, r = runs.size();
        results = new int[n][r][];
        maskLo = new long[n][r];
        maskHi = new long[n][r];
        java.util.stream.IntStream.range(0, n).parallel().filter(include).forEach(c -> build(c));
    }





    private void build(int c) {
        // opponent pieces in start, out of the mover's way
        GameState alone = new GameState(Config.a(c), Config.b(c), 0, 0,
                Config.unlocked(c), false, Config.started(c), true);
        for (int k = 0; k < runs.size(); k++) {
            int[] hand = runs.get(k).counts;
            Set<Integer> stuff = new LinkedHashSet<>();
            for (Turn.Outcome o : Turn.endStates(alone, hand)) {
                if (o.bonusRolls() != 0) throw new IllegalStateException("unexpected capture");
                stuff.add(Config.mover(o.state()));
            }
            results[c][k] = stuff.stream().mapToInt(Integer::intValue).toArray();
            long[] data = landingMask(alone, hand);
            maskLo[c][k] = data[0];
            maskHi[c][k] = data[1];
        }
    }


    /**
     * shared landing squares from s across all orders of hand h
     * two masks for squares 0-63 and 64-80
     */
    static long[] landingMask(GameState s, int[] h) {
        long[] mask = new long[2];
        landings(s, h.clone(), mask, new HashSet<>());
        return mask;
    }

    private record Key(GameState s, String hand) {}




    /** shared squares reachable across all throw orders */
    private static void landings(GameState s, int[] h, long[] mask, Set<Key> seen) {
        if (!seen.add(new Key(s, java.util.Arrays.toString(h)))) return;
        for (int i = 0; i < h.length; i++) {
            if (h[i] == 0) continue;
            for (Moves.Move m : Moves.legalMoves(s, Dice.VALUES[i])) {
                if (Board.isShared(m.to)) {
                    if (m.to < 64) mask[0] |= 1L << m.to;
                    else mask[1] |= 1L << (m.to - 64);
                }
                h[i]--;
                landings(m.result, h, mask, seen);
                h[i]++;
            }
        }
    }

    public int numRuns() { return runs.size(); }



    /** possible end setups for setup c and run k, without opponent interaction */
    public int[] results(int c, int k) { return results[c][k]; }


    /** opponent piece on a possible landing square, requiring full search */
    public boolean interacts(int myConfig, int k, int oppConfig) {
        return onMask(myConfig, k, Config.a(oppConfig)) || onMask(myConfig, k, Config.b(oppConfig));
    }





    private boolean onMask(int c, int k, int oppSquare) {
        int x = Board.toOpponent(oppSquare);       // opponent square in my numbering
        if (x == Board.NONE) return false;         // start circle, private squares, center
        return x < 64 ? (maskLo[c][k] >>> x & 1) != 0 : (maskHi[c][k] >>> (x - 64) & 1) != 0;
    }
}