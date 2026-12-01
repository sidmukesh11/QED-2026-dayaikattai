import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * rule-based strategies for any number of pieces
 *
 * outcome scores compared in order, remaining ties broken randomly
 * wins first and captures second for all strategies except random
 *
 * random: any legal play
 * hills: hill occupancy, safety, back-piece progress
 * runner: furthest safe piece, safety, front-piece progress
 * safety: lowest expected losses, pieces home, progress
 * hunter: capture chances, safety, progress
 * phase: hunter before the first capture, safety afterward
 * blocker: hills just ahead of opponents, safety, progress
 *
 * expected losses based on opponent landing chances, counting every stacked piece
 */
public final class Strategy {

    public final String name;
    private final Scorer scorer;

    interface Scorer {
        double[] score(Position before, NTurn.Outcome o);
    }

    private Strategy(String name, Scorer scorer) {
        this.name = name;
        this.scorer = scorer;
    }

    public static final String[] ALL = {"random", "hills", "runner", "safety", "hunter", "phase", "blocker"};



    public static Strategy byName(String name) {
        return switch (name) {
            case "random" -> new Strategy(name, null);
            case "hills" -> new Strategy(name, (b, o) -> join(
                    first(o), onHills(o.state()), -expectedLoss(o.state()), backFirst(o.state())));
            case "runner" -> new Strategy(name, (b, o) -> join(
                    first(o), furthestSafe(o.state()), -expectedLoss(o.state()), frontFirst(o.state())));
            case "safety" -> safety();
            case "hunter" -> hunter();
            case "phase" -> new Strategy(name, (b, o) ->
                    (b.myUnlocked ? safety() : hunter()).scorer.score(b, o));
            case "blocker" -> new Strategy(name, (b, o) -> join(
                    first(o), blocks(o.state()), -expectedLoss(o.state()), home(o.state()), progress(o.state())));
            default -> throw new IllegalArgumentException("unknown strategy: " + name);
        };
    }


    private static Strategy safety() {
        return new Strategy("safety", (b, o) -> join(
                first(o), -expectedLoss(o.state()), home(o.state()), progress(o.state())));
    }





    private static Strategy hunter() {
        return new Strategy("hunter", (b, o) -> join(
                first(o), threat(o.state()), -expectedLoss(o.state()), home(o.state()), progress(o.state())));
    }

    /** one outcome selected by scores or random choice */
    public NTurn.Outcome pick(Position before, List<NTurn.Outcome> outs, Random rng) {
        if (outs.size() == 1) {
            return outs.get(0);
        }
        if (scorer == null) {
            return outs.get(rng.nextInt(outs.size()));
        }
        List<NTurn.Outcome> top = new ArrayList<>();
        double[] topScore = null;
        for (NTurn.Outcome o : outs) {
            double[] sc = scorer.score(before, o);
            int cmp = topScore == null ? 1 : compare(sc, topScore);
            if (cmp > 0) {
                top.clear();
                top.add(o);
                topScore = sc;
            } else if (cmp == 0) {
                top.add(o);
            }
        }
        return top.get(rng.nextInt(top.size()));
    }




    @Override
    public String toString() {
        return name;
    }


    // scores

    /** win priority, then captures by bonus-roll count */
    private static double[] first(NTurn.Outcome o) {
        return new double[]{o.state().iWon() ? 1 : 0, o.bonusRolls()};
    }



    private static double home(Position s) {
        int n = 0;
        for (int x : s.my) {
            if (x == Board.CENTER) {
                n++;
            }
        }
        return n;
    }

    private static double progress(Position s) {
        double stuff = 0;
        for (int x : s.my) {
            stuff += x;
        }
        return stuff;
    }





    private static double onHills(Position s) {
        int n = 0;
        for (int x : s.my) {
            if (x > 0 && x < Board.CENTER && Board.isHill(x)) {
                n++;
            }
        }
        return n + home(s);
    }


    private static double furthestSafe(Position s) {
        int best = 0;
        for (int x : s.my) {
            if (x > 0 && !Board.isCapturable(x)) {
                best = Math.max(best, x);
            }
        }
        return best;
    }




    /** squares from back to front, favoring back-piece progress in ties */
    private static double[] backFirst(Position s) {
        double[] data = new double[s.my.length];
        for (int i = 0; i < data.length; i++) {
            data[i] = s.my[i];
        }
        return data;
    }

    /** squares from front to back, favoring front-piece progress in ties */
    private static double[] frontFirst(Position s) {
        double[] r = new double[s.my.length];
        for (int i = 0; i < r.length; i++) {
            r[i] = s.my[r.length - 1 - i];
        }
        return r;
    }



    /** expected number of my pieces reachable by the opponent's next run */
    static double expectedLoss(Position s) {
        double total = 0;
        for (int i = 0; i < s.my.length; i++) {
            int x = s.my[i];
            if (i > 0 && s.my[i - 1] == x) {
                continue;   // each square counted once
            }
            if (!Board.isCapturable(x)) {
                continue;
            }
            int stack = 0;
            for (int y : s.my) {
                if (y == x) {
                    stack++;
                }
            }
            int t = Board.toOpponent(x);   // my square in their numbering
            total += stack * hitFrom(s.opp, t, s.oppUnlocked);
        }
        return total;
    }





    /** expected number of opponent pieces reachable by my next run */
    static double threat(Position s) {
        double total = 0;
        for (int i = 0; i < s.opp.length; i++) {
            int y = s.opp[i];
            if (i > 0 && s.opp[i - 1] == y) {
                continue;
            }
            int x = Board.toOpponent(y);   // their square in my numbering
            if (x == Board.NONE || !Board.isCapturable(x)) {
                continue;
            }
            int stack = 0;
            for (int z : s.opp) {
                if (z == y) {
                    stack++;
                }
            }
            total += stack * hitFrom(s.my, x, s.myUnlocked);
        }
        return total;
    }


    /**
     * estimated chance of at least one piece reaching t in one run
     * pieces in one player's numbering
     * direct paths and, before the first capture, loop paths through 60 to 14
     */
    private static double hitFrom(int[] pieces, int t, boolean unlocked) {
        double miss = 1;
        for (int i = 0; i < pieces.length; i++) {
            int y = pieces[i];
            if (i > 0 && pieces[i - 1] == y) {
                continue;
            }
            int d;
            if (y >= 1 && y < t) {
                d = t - y;
            } else if (!unlocked && t >= 14 && t <= 60 && y > t && y <= 60) {
                d = (60 - y) + (t - 13);
            } else {
                continue;
            }
            if (d < HIT.length) {
                miss *= 1 - HIT[d];
            }
        }
        return 1 - miss;
    }




    /** occupied shared hills 1-12 squares ahead of an opponent piece */
    private static double blocks(Position s) {
        int n = 0;
        for (int i = 0; i < s.my.length; i++) {
            int x = s.my[i];
            if (i > 0 && s.my[i - 1] == x) {
                continue;
            }
            if (!Board.isHill(x) || !Board.isShared(x)) {
                continue;
            }
            int t = Board.toOpponent(x);
            for (int y : s.opp) {
                if (y >= 1 && t - y >= 1 && t - y <= 12) {
                    n++;
                    break;
                }
            }
        }
        return n;
    }

    // helpers

    private static double[] join(Object... parts) {
        List<Double> out = new ArrayList<>();
        for (Object p : parts) {
            if (p instanceof double[] a) {
                for (double v : a) {
                    out.add(v);
                }
            } else {
                out.add(((Number) p).doubleValue());
            }
        }
        double[] thing = new double[out.size()];
        for (int i = 0; i < thing.length; i++) {
            thing[i] = out.get(i);
        }
        return thing;
    }



    private static int compare(double[] a, double[] b) {
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) {
                return a[i] > b[i] ? 1 : -1;
            }
        }
        return 0;
    }

    /** subset-sum chances by distance for one run, across all throw orders */
    static final double[] HIT = new double[120];
    static {
        List<Dice.Run> runs = Dice.enumerateRuns(8);
        double total = 0;
        for (Dice.Run r : runs) {
            total += r.prob;
        }
        for (Dice.Run r : runs) {
            Set<Integer> sums = new HashSet<>();
            sums.add(0);
            for (int v : r.asList()) {
                Set<Integer> next = new HashSet<>(sums);
                for (int s : sums) {
                    next.add(s + v);
                }
                sums = next;
            }
            for (int d : sums) {
                if (d > 0 && d < HIT.length) {
                    HIT[d] += r.prob / total;
                }
            }
        }
    }
}