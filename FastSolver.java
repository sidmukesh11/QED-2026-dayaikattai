import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

/**
 * value iteration for the two-piece game
 * directly numbered positions with values in one array
 * precomputed own moves when no opponent piece occupies a possible landing square
 * parallel sweeps across cpu cores
 */
public final class FastSolver {

    private final List<Dice.Run> runs;
    private final double[] runProb;
    private final long[] runKey;   // packed hand for each run
    private final OwnMoves own;
    private final double[] V;
    private int[][] layers;        // 0 for both captured, 1 for one, 2 for neither

    // added hands and probabilities for one or two bonus runs
    private final long[][] bonusKey = new long[3][];
    private final double[][] bonusProb = new double[3][];

    // caches for full searches
    private record HandKey(int config, long hand) {}
    private record ShapeKey(int config, long hand, int pattern) {}
    private record Shape(int[] myCfg, int[] capSquare, long[] rest, int[] bonus) {}

    private final ConcurrentHashMap<HandKey, long[]> masks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<ShapeKey, Shape> shapes = new ConcurrentHashMap<>();

    public final LongAdder fastCount = new LongAdder(), slowCount = new LongAdder();

    public FastSolver(int maxExtras, IntPredicate includeConfig) {
        runs = Dice.enumerateRuns(maxExtras);
        int r = runs.size();
        runProb = new double[r];
        runKey = new long[r];
        double total = 0;
        for (Dice.Run run : runs) {
            total += run.prob;
        }
        for (int k = 0; k < r; k++) {
            runProb[k] = runs.get(k).prob / total;
            runKey[k] = pack(runs.get(k).counts);
        }
        buildBonus();

        own = new OwnMoves(runs, includeConfig);

        // layer sizes counted before allocation
        int[] size = new int[3];
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 1) {
                layers = new int[][]{new int[size[0]], new int[size[1]], new int[size[2]]};
            }
            int[] fill = new int[3];
            for (int m = 0; m < Config.COUNT; m++) {
                if (!includeConfig.test(m) || Config.finished(m)) {
                    continue;
                }
                for (int o = 0; o < Config.COUNT; o++) {
                    if (!includeConfig.test(o) || Config.finished(o) || !Config.compatible(m, o)) {
                        continue;
                    }
                    int L = 2 - (Config.unlocked(m) ? 1 : 0) - (Config.unlocked(o) ? 1 : 0);
                    if (pass == 0) {
                        size[L]++;
                    } else {
                        layers[L][fill[L]++] = Config.index(m, o);
                    }
                }
            }
        }

        V = new double[Config.COUNT * Config.COUNT];
        java.util.Arrays.fill(V, 0.5);
    }



    // hands

    /** packed hand counts, 6 bits per throw value */
    static long pack(int[] h) {
        long data = 0;
        for (int i = 0; i < h.length; i++) {
            data |= (long) h[i] << (6 * i);
        }
        return data;
    }

    static int[] unpack(long k) {
        int[] stuff = new int[Dice.VALUES.length];
        for (int i = 0; i < stuff.length; i++) {
            stuff[i] = (int) (k >>> (6 * i) & 63);
        }
        return stuff;
    }





    private void buildBonus() {
        bonusKey[1] = runKey.clone();
        bonusProb[1] = runProb.clone();
        Map<Long, Double> two = new HashMap<>();
        for (int i = 0; i < runKey.length; i++) {
            for (int j = 0; j < runKey.length; j++) {
                two.merge(runKey[i] + runKey[j], runProb[i] * runProb[j], Double::sum);
            }
        }
        bonusKey[2] = new long[two.size()];
        bonusProb[2] = new double[two.size()];
        int thing = 0;
        for (Map.Entry<Long, Double> e : two.entrySet()) {
            bonusKey[2][thing] = e.getKey();
            bonusProb[2][thing++] = e.getValue();
        }
    }


    // values

    /** turn-passing value with opponent setup o against my new setup c */
    private double pass(int o, int c) {
        return Config.finished(c) ? 1.0 : 1.0 - V[Config.index(o, c)];
    }




    /** mover win probability for setups m and o using current values */
    private double positionValue(int m, int o) {
        double v = 0;
        for (int k = 0; k < runKey.length; k++) {
            double w;
            if (!own.interacts(m, k, o)) {
                fastCount.increment();
                w = 0;
                for (int c : own.results(m, k)) {
                    w = Math.max(w, pass(o, c));
                }
            } else {
                slowCount.increment();
                w = slowW(m, o, runKey[k]);
            }
            v += runProb[k] * w;
        }
        return v;
    }

    /** hand value for mover setup m against opponent setup o */
    private double slowW(int m, int o, long hand) {
        long[] mask = masks.computeIfAbsent(new HandKey(m, hand), hk -> {
            GameState alone = new GameState(Config.a(m), Config.b(m), 0, 0,
                    Config.unlocked(m), false, Config.started(m), true);
            return OwnMoves.landingMask(alone, unpack(hand));
        });
        int x1 = inMask(mask, Config.a(o)), x2 = inMask(mask, Config.b(o));
        int pattern = Math.min(x1, x2) * 81 + Math.max(x1, x2);
        Shape sh = shapes.computeIfAbsent(new ShapeKey(m, hand, pattern),
                sk -> buildShape(m, hand, pattern));

        double best = 0;
        for (int i = 0; i < sh.myCfg.length; i++) {
            int c = sh.myCfg[i];
            double val;
            if (Config.finished(c)) {
                val = 1.0;
            } else {
                int o2 = o;
                if (sh.capSquare[i] != 0) {
                    o2 = sendHome(o, Board.toOpponent(sh.capSquare[i]));
                }
                if (sh.bonus[i] == 0) {
                    val = pass(o2, c);
                } else {
                    long[] keys = bonusKey[sh.bonus[i]];
                    double[] probs = bonusProb[sh.bonus[i]];
                    val = 0;
                    for (int j = 0; j < keys.length; j++) {
                        val += probs[j] * slowW(c, o2, sh.rest[i] + keys[j]);
                    }
                }
            }
            best = Math.max(best, val);
        }
        return best;
    }



    /** opponent square in my numbering if in the landing mask, otherwise 0 */
    private static int inMask(long[] mask, int theirSquare) {
        int x = Board.toOpponent(theirSquare);
        if (x == Board.NONE) {
            return 0;
        }
        boolean on = x < 64 ? (mask[0] >>> x & 1) != 0 : (mask[1] >>> (x - 64) & 1) != 0;
        return on ? x : 0;
    }





    /** opponent setup with all pieces on their square t returned to start */
    private static int sendHome(int o, int t) {
        int a = Config.a(o) == t ? 0 : Config.a(o);
        int b = Config.b(o) == t ? 0 : Config.b(o);
        return Config.id(a, b, Config.unlocked(o), Config.started(o));
    }


    /** full-search outcomes for a setup, hand, and opponent pattern */
    private Shape buildShape(int m, long hand, int pattern) {
        int x1 = pattern / 81, x2 = pattern % 81;
        int t1 = x1 == 0 ? 0 : Board.toOpponent(x1);
        int t2 = x2 == 0 ? 0 : Board.toOpponent(x2);
        GameState rep = new GameState(Config.a(m), Config.b(m), t1, t2,
                Config.unlocked(m), true, Config.started(m), true);
        List<Turn.Outcome> outs = Turn.endStates(rep, unpack(hand));
        int n = outs.size();
        int[] myCfg = new int[n], cap = new int[n], bonus = new int[n];
        long[] rest = new long[n];
        for (int i = 0; i < n; i++) {
            Turn.Outcome out = outs.get(i);
            myCfg[i] = Config.mover(out.state());
            bonus[i] = out.bonusRolls();
            int[] left = new int[Dice.VALUES.length];
            for (int v : out.remaining()) {
                left[Dice.indexOf(v)]++;
            }
            rest[i] = pack(left);
            if (out.bonusRolls() > 0) {
                // captured pattern square identified by missing opponent pieces
                boolean t1Gone = t1 != 0 && out.state().opp0 != t1 && out.state().opp1 != t1;
                cap[i] = t1Gone ? x1 : x2;
            }
        }
        return new Shape(myCfg, cap, rest, bonus);
    }




    // solving

    /** layer-by-layer solution by capture status */
    public void solve(double tol, int maxSweeps, boolean verbose) {
        String[] names = {"both captured", "one captured", "neither captured"};
        for (int L = 0; L < 3; L++) {
            int[] pos = layers[L];
            long t0 = System.currentTimeMillis();
            int sweep = 0;
            double change = 1;
            while (change >= tol && sweep < maxSweeps) {
                sweep++;
                change = IntStream.range(0, pos.length).parallel().mapToDouble(i -> {
                    int p = pos[i];
                    double v = positionValue(Config.moverOf(p), Config.oppOf(p));
                    double d = Math.abs(v - V[p]);
                    V[p] = v;
                    return d;
                }).max().orElse(0);

                if (verbose && (sweep <= 3 || sweep % 10 == 0)) {
                    System.out.printf("layer %d, sweep %d: change %.2e, %d patterns%n",
                            L, sweep, change, shapes.size());
                }
            }
            if (verbose) {
                System.out.printf("layer %d (%s): %d positions, %d sweeps, %.1f s%n",
                        L, names[L], pos.length, sweep, (System.currentTimeMillis() - t0) / 1000.0);
            }
        }
    }

    // queries

    public int numPositions() {
        return layers[0].length + layers[1].length + layers[2].length;
    }



    public int numPatterns() {
        return shapes.size();
    }


    public int[] layer(int L) {
        return layers[L];
    }





    public double valueAt(int index) {
        return V[index];
    }

    public double value(GameState s) {
        return V[Config.index(Config.mover(s), Config.opponent(s))];
    }




    /** position recomputation from current values for timing samples */
    public double recompute(int index) {
        return positionValue(Config.moverOf(index), Config.oppOf(index));
    }
}