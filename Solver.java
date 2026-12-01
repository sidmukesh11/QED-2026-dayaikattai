import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * value iteration for dayaikattai
 *
 * position value: win probability for the player starting a turn, under optimal play
 * hand value: best reachable option
 * winning option: 1
 * passing option: 1 minus the opponent's position value
 * capture option: expected value after bonus throws
 *
 * precomputed options for each position and run
 * runs capped at the extra-throw limit, probabilities rescaled to sum to 1
 */
public final class Solver {

    private static final int WIN = -1;   // mover win
    // nonnegative option: opponent position index after passing
    // option <= -2: capture, bonus node at -option - 2

    private final List<Dice.Run> runs;
    private final double[] runProb;      // rescaled probabilities, sum of 1

    private final List<GameState> states = new ArrayList<>();
    private final Map<GameState, Integer> index = new HashMap<>();
    private final List<int[][]> choices = new ArrayList<>();   // options by state and run

    // bonus nodes after captures, with random throws followed by another choice
    private final List<double[]> bonusProb = new ArrayList<>();
    private final List<int[][]> bonusChoices = new ArrayList<>();
    private final Map<String, Integer> bonusIndex = new HashMap<>();
    private final Map<Integer, List<Object[]>> combinedBonusCache = new HashMap<>();

    private double[] V;

    public Solver(GameState start, int maxExtras) {
        runs = Dice.enumerateRuns(maxExtras);
        runProb = new double[runs.size()];
        double total = 0;
        for (Dice.Run r : runs) {
            total += r.prob;
        }
        for (int i = 0; i < runs.size(); i++) {
            runProb[i] = runs.get(i).prob / total;
        }
        precompute(start);
    }



    // setup

    private int indexOf(GameState s) {
        Integer i = index.get(s);
        if (i != null) {
            return i;
        }
        int id = states.size();
        states.add(s);
        index.put(s, id);
        choices.add(null);   // placeholder for precomputed options
        return id;
    }

    /** reachable positions and their options from start */
    private void precompute(GameState start) {
        indexOf(start);
        for (int i = 0; i < states.size(); i++) {   // growing list as positions are found
            GameState s = states.get(i);
            int[][] perRun = new int[runs.size()][];
            for (int r = 0; r < runs.size(); r++) {
                perRun[r] = optionsFor(s, runs.get(r).counts);
            }
            choices.set(i, perRun);
        }
        V = new double[states.size()];
        java.util.Arrays.fill(V, 0.5);
    }





    /** distinct options from s with hand h */
    private int[] optionsFor(GameState s, int[] h) {
        Set<Integer> stuff = new LinkedHashSet<>();
        for (Turn.Outcome o : Turn.endStates(s, h)) {
            if (o.state().iWon()) {
                stuff.add(WIN);
            } else if (o.bonusRolls() == 0) {
                stuff.add(indexOf(o.state().flip()));
            } else {
                stuff.add(-2 - bonusNode(o.state(), o.remaining(), o.bonusRolls()));
            }
        }
        int[] out = new int[stuff.size()];
        int k = 0;
        for (int x : stuff) {
            out[k++] = x;
        }
        return out;
    }


    /** bonus node for s, remaining throws, and n bonus runs */
    private int bonusNode(GameState s, List<Integer> remaining, int n) {
        String key = s.hashCode() + "|" + remaining + "|" + n;
        Integer id = bonusIndex.get(key);
        if (id != null) {
            return id;
        }

        List<Object[]> combos = combinedBonus(n);   // entries of hand counts and probability
        double[] probs = new double[combos.size()];
        int[][] opts = new int[combos.size()][];
        int[] base = new int[Dice.VALUES.length];
        for (int v : remaining) {
            base[Dice.indexOf(v)]++;
        }
        for (int j = 0; j < combos.size(); j++) {
            int[] add = (int[]) combos.get(j)[0];
            int[] hand = base.clone();
            for (int k = 0; k < hand.length; k++) {
                hand[k] += add[k];
            }
            probs[j] = (Double) combos.get(j)[1];
            opts[j] = optionsFor(s, hand);
        }
        id = bonusProb.size();
        bonusProb.add(probs);
        bonusChoices.add(opts);
        bonusIndex.put(key, id);
        return id;
    }




    /** combined hands and probabilities for n bonus runs, equal hands merged */
    private List<Object[]> combinedBonus(int n) {
        List<Object[]> cached = combinedBonusCache.get(n);
        if (cached != null) {
            return cached;
        }
        Map<String, Object[]> merged = new HashMap<>();
        merged.put(java.util.Arrays.toString(new int[Dice.VALUES.length]),
                new Object[]{new int[Dice.VALUES.length], 1.0});
        for (int k = 0; k < n; k++) {
            Map<String, Object[]> next = new HashMap<>();
            for (Object[] e : merged.values()) {
                int[] h = (int[]) e[0];
                double p = (Double) e[1];
                for (int r = 0; r < runs.size(); r++) {
                    int[] h2 = h.clone();
                    for (int i = 0; i < h2.length; i++) {
                        h2[i] += runs.get(r).counts[i];
                    }
                    String key = java.util.Arrays.toString(h2);
                    Object[] old = next.get(key);
                    if (old == null) {
                        next.put(key, new Object[]{h2, p * runProb[r]});
                    } else {
                        old[1] = (Double) old[1] + p * runProb[r];
                    }
                }
            }
            merged = next;
        }
        List<Object[]> data = new ArrayList<>(merged.values());
        combinedBonusCache.put(n, data);
        return data;
    }



    // values

    private double optionValue(int o) {
        if (o == WIN) {
            return 1.0;
        }
        if (o >= 0) {
            return 1.0 - V[o];
        }
        int b = -o - 2;
        double[] p = bonusProb.get(b);
        int[][] opts = bonusChoices.get(b);
        double sum = 0;
        for (int j = 0; j < p.length; j++) {
            sum += p[j] * best(opts[j]);
        }
        return sum;
    }

    /** best option value, with unchanged turn passing when no move is possible */
    private double best(int[] opts) {
        double thing = 0;
        for (int o : opts) {
            thing = Math.max(thing, optionValue(o));
        }
        return thing;
    }





    /**
     * value iteration up to the tolerance or sweep limit
     * in-place updates with new values available immediately
     * sweep count as the result
     */
    public int solve(double tol, int maxSweeps, boolean verbose) {
        for (int sweep = 1; sweep <= maxSweeps; sweep++) {
            double maxChange = 0;
            for (int i = 0; i < states.size(); i++) {
                int[][] perRun = choices.get(i);
                double v = 0;
                for (int r = 0; r < perRun.length; r++) {
                    v += runProb[r] * best(perRun[r]);
                }
                maxChange = Math.max(maxChange, Math.abs(v - V[i]));
                V[i] = v;
            }
            if (verbose) {
                System.out.printf("sweep %d, max change %.3e%n", sweep, maxChange);
            }
            if (maxChange < tol) {
                return sweep;
            }
        }
        return maxSweeps;
    }


    // queries

    public int numStates() {
        return states.size();
    }




    public int numBonusNodes() {
        return bonusProb.size();
    }

    /** win probability for the player starting a turn in a reached position */
    public double value(GameState s) {
        Integer i = index.get(s);
        if (i == null) {
            throw new IllegalArgumentException("unknown position: " + s);
        }
        return V[i];
    }



    public boolean knows(GameState s) {
        return index.containsKey(s);
    }





    /** random hand counts from the solver's capped run distribution */
    public int[] sampleRun(java.util.Random rng) {
        double u = rng.nextDouble();
        for (int r = 0; r < runs.size(); r++) {
            u -= runProb[r];
            if (u < 0) {
                return runs.get(r).counts.clone();
            }
        }
        return runs.get(runs.size() - 1).counts.clone();
    }


    /** stopping-point value for move selection */
    public double outcomeValue(Turn.Outcome o) {
        if (o.state().iWon()) {
            return 1.0;
        }
        if (o.bonusRolls() == 0) {
            return 1.0 - value(o.state().flip());
        }
        return optionValue(-2 - bonusNode(o.state(), o.remaining(), o.bonusRolls()));
    }
}