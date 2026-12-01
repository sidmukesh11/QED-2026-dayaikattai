import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * playing a whole hand of throws with any number of pieces
 */
public final class NTurn {

    private NTurn() {}



    /**
     * stopping points for a hand
     * bonusrolls == 0: turn over or game won, leftover throws forfeited
     * bonusrolls > 0: capture, with bonus throws to add to rest before continuing
     */
    public record Outcome(Position state, long rest, int bonusRolls) {
        public List<Integer> remaining() { return toList(rest); }


        @Override
        public String toString() {
            return state + " left " + remaining() + (bonusRolls > 0 ? " +" + bonusRolls + " bonus" : "");
        }
    }




    // packed hands

    public static long pack(int[] counts) {
        long data = 0;
        for (int i = 0; i < counts.length; i++) data |= (long) counts[i] << (6 * i);
        return data;
    }

    public static int count(long hand, int i) { return (int) (hand >>> (6 * i) & 63); }



    public static long remove(long hand, int i) { return hand - (1L << (6 * i)); }





    public static int size(long hand) {
        int stuff = 0;
        for (int i = 0; i < Dice.VALUES.length; i++) stuff += count(hand, i);
        return stuff;
    }


    /** hand from throw values, such as hand(6, 5, 1, 4) */
    public static long hand(int... throwsInHand) {
        long h = 0;
        for (int v : throwsInHand) {
            int i = Dice.indexOf(v);
            if (i < 0) throw new IllegalArgumentException("invalid throw: " + v);
            h += 1L << (6 * i);
        }
        return h;
    }




    public static List<Integer> toList(long hand) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < Dice.VALUES.length; i++)
            for (int k = 0; k < count(hand, i); k++) out.add(Dice.VALUES[i]);
        return out;
    }

    // maximum play

    private record Key(Position s, long hand) {}



    public static int maxPlayable(Position s, long h) {
        return maxPlayable(s, h, new HashMap<>());
    }


    private static int maxPlayable(Position s, long h, Map<Key, Integer> memo) {
        Key key = new Key(s, h);
        Integer cached = memo.get(key);
        if (cached != null) return cached;
        int n = size(h), best = 0;
        outer:
        for (int i = 0; i < Dice.VALUES.length; i++) {
            if (count(h, i) == 0) continue;
            for (NMoves.Move m : NMoves.legalMoves(s, Dice.VALUES[i])) {
                int c = m.result().iWon() ? n : 1 + maxPlayable(m.result(), remove(h, i), memo);
                if (c > best) best = c;
                if (best == n) break outer;
            }
        }
        memo.put(key, best);
        return best;
    }





    private static List<NMoves.Move> allowedMoves(Position s, long h, Map<Key, Integer> memo) {
        List<NMoves.Move> allowed = new ArrayList<>();
        int target = maxPlayable(s, h, memo);
        if (target == 0) return allowed;
        int n = size(h);
        for (int i = 0; i < Dice.VALUES.length; i++) {
            if (count(h, i) == 0) continue;
            for (NMoves.Move m : NMoves.legalMoves(s, Dice.VALUES[i])) {
                int c = m.result().iWon() ? n : 1 + maxPlayable(m.result(), remove(h, i), memo);
                if (c == target) allowed.add(m);
            }
        }
        return allowed;
    }

    // choosing a play for simulations

    /** throw limit for exhaustive hand searches */
    public static final int EXACT_LIMIT = 6;



    /**
     * strategy play from s with hand h, until a win, capture, or turn end
     */
    public static Outcome choose(Position s, long h, Strategy st, java.util.Random rng) {
        if (size(h) <= EXACT_LIMIT) return st.pick(s, endStates(s, h), rng);
        Position before = s;
        Map<Key, Integer> memo = new HashMap<>();
        while (true) {
            List<NMoves.Move> moves = allowedMoves(s, h, memo);
            if (moves.isEmpty()) return new Outcome(s, h, 0);
            List<Outcome> options = new ArrayList<>();
            for (NMoves.Move m : moves) {
                long rest = remove(h, Dice.indexOf(m.throwValue()));
                options.add(new Outcome(m.result(), rest, m.result().iWon() ? 0 : m.captures()));
            }
            Outcome thing = st.pick(before, options, rng);
            if (thing.state().iWon() || thing.bonusRolls() > 0) return thing;
            s = thing.state();
            h = thing.rest();
            if (size(h) <= EXACT_LIMIT) return st.pick(before, endStates(s, h), rng);
        }
    }




    // playing a hand

    /** distinct stopping points from s with hand h */
    public static List<Outcome> endStates(Position s, long h) {
        Set<Outcome> found = new LinkedHashSet<>();
        explore(s, h, found, new HashSet<>(), new HashMap<>());
        return new ArrayList<>(found);
    }


    private static void explore(Position s, long h, Set<Outcome> found, Set<Key> visited, Map<Key, Integer> memo) {
        if (!visited.add(new Key(s, h))) return;
        List<NMoves.Move> moves = allowedMoves(s, h, memo);
        if (moves.isEmpty()) {
            found.add(new Outcome(s, h, 0));
            return;
        }
        for (NMoves.Move m : moves) {
            long rest = remove(h, Dice.indexOf(m.throwValue()));
            if (m.result().iWon()) found.add(new Outcome(m.result(), rest, 0));
            else if (m.captures() > 0) found.add(new Outcome(m.result(), rest, m.captures()));
            else explore(m.result(), rest, found, visited, memo);
        }
    }
}