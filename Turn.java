import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * whole-hand play for one turn
 *
 * hand counts indexed by throw values: 1, 2, 3, 4, 5, 6, 12
 * maximum play based on throws currently in hand
 * wins counted as playing all remaining throws
 * new bonus throws added after captures, followed by a fresh maximum-play count
 *
 * stopping points at turn end, a win, or a capture awaiting bonus rolls
 * cached results by position and remaining hand
 */
public final class Turn {

    private Turn() {}



    /**
     * hand stopping point
     * zero bonus rolls: turn over with leftovers forfeited, or game won
     * positive bonus rolls: capture, with new runs to add before continuing
     */
    public record Outcome(GameState state, List<Integer> remaining, int bonusRolls) {
        @Override
        public String toString() {
            return state + " left " + remaining + (bonusRolls > 0 ? " +" + bonusRolls + " bonus" : "");
        }
    }

    /** position and remaining throws for memoization */
    private record Key(GameState state, long hand) {}





    private static long pack(int[] h) {
        long data = 0;
        for (int c : h) {
            data = data * 64 + c;   // up to 63 of each throw value
        }
        return data;
    }


    // hand helpers

    /** hand from throw values, such as hand(6, 5, 1, 4) */
    public static int[] hand(int... throwsInHand) {
        int[] h = new int[Dice.VALUES.length];
        for (int v : throwsInHand) {
            int i = Dice.indexOf(v);
            if (i < 0) {
                throw new IllegalArgumentException("invalid throw: " + v);
            }
            h[i]++;
        }
        return h;
    }




    public static int size(int[] h) {
        int stuff = 0;
        for (int c : h) {
            stuff += c;
        }
        return stuff;
    }

    /** hand copy with one throw at index i removed */
    static int[] without(int[] h, int i) {
        int[] thing = h.clone();
        thing[i]--;
        return thing;
    }



    /** sorted throw values from the hand */
    public static List<Integer> toList(int[] h) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < h.length; i++) {
            for (int k = 0; k < h[i]; k++) {
                out.add(Dice.VALUES[i]);
            }
        }
        return out;
    }





    // maximum play

    /** maximum playable throw count from s with hand h */
    public static int maxPlayable(GameState s, int[] h) {
        return maxPlayable(s, h, new HashMap<>());
    }


    private static int maxPlayable(GameState s, int[] h, Map<Key, Integer> memo) {
        Key key = new Key(s, pack(h));
        Integer cached = memo.get(key);
        if (cached != null) {
            return cached;
        }
        int best = 0;
        int n = size(h);
        outer:
        for (int i = 0; i < h.length; i++) {
            if (h[i] == 0) {
                continue;
            }
            for (Moves.Move m : Moves.legalMoves(s, Dice.VALUES[i])) {
                int count = m.result.iWon() ? n : 1 + maxPlayable(m.result, without(h, i), memo);
                if (count > best) {
                    best = count;
                }
                if (best == n) {
                    break outer;   // all throws accounted for
                }
            }
        }
        memo.put(key, best);
        return best;
    }




    /** moves satisfying maximum play, empty at turn end */
    public static List<Moves.Move> allowedMoves(GameState s, int[] h) {
        return allowedMoves(s, h, new HashMap<>());
    }

    private static List<Moves.Move> allowedMoves(GameState s, int[] h, Map<Key, Integer> memo) {
        List<Moves.Move> allowed = new ArrayList<>();
        int target = maxPlayable(s, h, memo);
        if (target == 0) {
            return allowed;
        }
        int n = size(h);
        for (int i = 0; i < h.length; i++) {
            if (h[i] == 0) {
                continue;
            }
            for (Moves.Move m : Moves.legalMoves(s, Dice.VALUES[i])) {
                int count = m.result.iWon() ? n : 1 + maxPlayable(m.result, without(h, i), memo);
                if (count == target) {
                    allowed.add(m);
                }
            }
        }
        return allowed;
    }



    // playing a hand

    /** distinct stopping points from s with hand h */
    public static List<Outcome> endStates(GameState s, int[] h) {
        Set<Outcome> found = new LinkedHashSet<>();
        explore(s, h, found, new HashSet<>(), new HashMap<>());
        return new ArrayList<>(found);
    }


    private static void explore(GameState s, int[] h, Set<Outcome> found,
                                Set<Key> visited, Map<Key, Integer> memo) {
        if (!visited.add(new Key(s, pack(h)))) {
            return;   // previously explored position and hand
        }
        List<Moves.Move> moves = allowedMoves(s, h, memo);
        if (moves.isEmpty()) {
            found.add(new Outcome(s, toList(h), 0));   // turn over, leftovers forfeited
            return;
        }
        for (Moves.Move m : moves) {
            int[] rest = without(h, Dice.indexOf(m.throwValue));
            if (m.result.iWon()) {
                found.add(new Outcome(m.result, toList(rest), 0));
            } else if (m.captures > 0) {
                found.add(new Outcome(m.result, toList(rest), m.captures));
            } else {
                explore(m.result, rest, found, visited, memo);
            }
        }
    }
}