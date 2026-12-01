import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * move estimates from simulated games using the chosen strategy
 * worse options dropped early, more games for the remaining options
 * position and throws set below
 */
public class BestMove {

    // my pieces in my numbering, opponent pieces in theirs
    // 0 for start, 80 for home, 1-6 pieces each
    static int[] MY_PIECES = {64, 54, 74, 72, 80, 80};
    static int[] OPP_PIECES = {70, 74, 80, 80, 80, 80};

    static boolean I_HAVE_CAPTURED = true;     // capture needed for movement past 60
    static boolean OPP_HAS_CAPTURED = true;
    static boolean I_HAVE_STARTED = true;      // first entry with a 1 completed
    static boolean OPP_HAS_STARTED = true;

    static int[] MY_THROWS = {2};

    static String ROLLOUT = "blocker";   // strategy for simulated games
    static int BUDGET = 100000;          // simulation budget
    static int SHOW_TOP = 10;            // top plays to print

    public static void main(String[] args) {
        String data = checkInput();
        if (data != null) {
            System.out.println("invalid position: " + data);
            return;
        }
        Position s = new Position(MY_PIECES, OPP_PIECES, I_HAVE_CAPTURED, OPP_HAS_CAPTURED,
                I_HAVE_STARTED, OPP_HAS_STARTED);
        long hand = NTurn.hand(MY_THROWS);
        System.out.println("position: " + s);
        System.out.println("throws: " + NTurn.toList(hand));
        System.out.println("strategy: " + ROLLOUT + ", budget " + BUDGET + " games\n");

        long t0 = System.currentTimeMillis();
        List<Result> results = evaluate(s, hand, Strategy.byName(ROLLOUT), BUDGET, 1);
        results.sort((a, b) -> Double.compare(b.mean(), a.mean()));

        System.out.printf("%d options%n%n", results.size());
        System.out.printf("%-4s %-52s %-12s %-9s %s%n",
                "rank", "result", "win chance", "+/-", "games");
        for (int k = 0; k < Math.min(SHOW_TOP, results.size()); k++) {
            Result r = results.get(k);
            System.out.printf("%-4d %-52s %-12s %-9s %d%s%n", k + 1, describe(r.outcome),
                    String.format("%.1f%%", 100 * r.mean()),
                    String.format("%.1f%%", 200 * r.se()), r.games,
                    r.dropped ? " (dropped)" : "");
        }
        if (results.size() > SHOW_TOP) {
            System.out.printf("%d more options; increase SHOW_TOP to see them%n",
                    results.size() - SHOW_TOP);
        }
        System.out.printf("%n+/- roughly 95%% confidence, %.1f s%n",
                (System.currentTimeMillis() - t0) / 1000.0);
    }



    /** input error message, or null for valid input */
    static String checkInput() {
        if (MY_PIECES.length != OPP_PIECES.length) {
            return "piece counts must match; use 80 for home";
        }
        if (MY_PIECES.length < 1 || MY_PIECES.length > 6) {
            return "use 1-6 pieces each";
        }
        for (int x : MY_PIECES) {
            if (x < 0 || x > 80) {
                return "my square " + x + " outside 0-80";
            }
            if (x > 60 && x < 80 && !I_HAVE_CAPTURED) {
                return "my piece on " + x + " needs a capture to pass 60";
            }
        }
        for (int y : OPP_PIECES) {
            if (y < 0 || y > 80) {
                return "opponent square " + y + " outside 0-80";
            }
            if (y > 60 && y < 80 && !OPP_HAS_CAPTURED) {
                return "opponent piece on " + y + " needs a capture to pass 60";
            }
        }

        boolean allHome = true;
        for (int x : MY_PIECES) {
            if (x != 80) {
                allHome = false;
            }
        }
        if (allHome) {
            return "already won";
        }

        allHome = true;
        for (int y : OPP_PIECES) {
            if (y != 80) {
                allHome = false;
            }
        }
        if (allHome) {
            return "opponent already won";
        }

        for (int x : MY_PIECES) {
            for (int y : OPP_PIECES) {
                if (Board.toOpponent(x) != Board.NONE && Board.toOpponent(x) == y) {
                    return "shared square occupied by both: my " + x + ", opponent " + y;
                }
            }
        }
        for (int t : MY_THROWS) {
            if (Dice.indexOf(t) < 0) {
                return "invalid throw " + t + "; use 1, 2, 3, 4, 5, 6 or 12";
            }
        }
        return null;
    }





    static String describe(NTurn.Outcome o) {
        String stuff = "pieces " + java.util.Arrays.toString(o.state().my);
        if (o.state().iWon()) {
            return stuff + ", win";
        }
        if (o.bonusRolls() > 0) {
            return stuff + ", capture, left " + o.remaining() + " +" + o.bonusRolls() + " bonus";
        }
        return stuff;
    }

    public static final class Result {
        final NTurn.Outcome outcome;
        double wins;
        int games;
        boolean dropped;

        Result(NTurn.Outcome o) {
            outcome = o;
        }


        double mean() {
            return games == 0 ? 0 : wins / games;
        }




        double se() {
            double p = mean();
            return games == 0 ? 1 : Math.sqrt(Math.max(p * (1 - p), 1e-4) / games);
        }
    }



    /**
     * simulations for each option, with worse options dropped along the way
     * another round of games for each surviving option
     * drop threshold of 3 combined standard errors below the best estimate
     */
    public static List<Result> evaluate(Position s, long hand, Strategy rollout, int budget, long seed) {
        List<Result> all = new ArrayList<>();
        for (NTurn.Outcome o : NTurn.endStates(s, hand)) {
            all.add(new Result(o));
        }
        if (all.size() == 1) {
            return all;
        }

        // equal first-round samples for all options
        int round = Math.max(50, Math.min(500, budget / (4 * all.size())));
        int used = 0, roundNo = 0;
        while (true) {
            List<Result> alive = new ArrayList<>();
            for (Result r : all) {
                if (!r.dropped) {
                    alive.add(r);
                }
            }
            if (alive.size() <= 1) {
                break;
            }
            if (roundNo > 0 && used + round * alive.size() > budget) {
                break;   // first round guaranteed
            }

            for (Result r : alive) {
                final int base = r.games;
                final long dummy = seed * 7919 + all.indexOf(r) * 1000003L;
                r.wins += IntStream.range(0, round).parallel().mapToDouble(g ->
                        Sim.playOutcome(r.outcome, rollout, new Random(dummy + base + g))).sum();
                r.games += round;
                used += round;
            }

            Result best = alive.get(0);
            for (Result r : alive) {
                if (r.mean() > best.mean()) {
                    best = r;
                }
            }
            for (Result r : alive) {
                if (r != best && r.mean() + 3 * Math.hypot(r.se(), best.se()) < best.mean()) {
                    r.dropped = true;
                }
            }
            if (++roundNo % 2 == 0) {
                round *= 2;
            }
        }
        return all;
    }
}