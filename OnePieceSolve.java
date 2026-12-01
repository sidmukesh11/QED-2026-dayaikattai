import java.util.List;
import java.util.Random;

/**
 * exact one-piece solution and checks on the real board
 * each player's second piece already home on square 80
 */
public class OnePieceSolve {

    static final int MAX_EXTRAS = 4;      // up to 4 extra throws, covering >99% of runs

    private static int failures = 0;

    private static void check(String name, boolean ok, String data) {
        System.out.printf("%s %s%s%n", ok ? "pass" : "fail", name, data.isEmpty() ? "" : " (" + data + ")");
        if (!ok) failures++;
    }



    /** one piece each, with the other pieces already home */
    static GameState one(int me, int opp, boolean myUnlocked, boolean oppUnlocked) {
        return new GameState(me, Board.CENTER, opp, Board.CENTER, myUnlocked, oppUnlocked,
                me != 0 || myUnlocked, opp != 0 || oppUnlocked);
    }

    interface Policy { Turn.Outcome pick(List<Turn.Outcome> outs, Random rng); }





    /** one game, returning 0 for a first-player win or 1 for a second-player win */
    static int playGame(Solver solver, GameState start, Policy first, Policy second, Random rng) {
        GameState s = start;
        int player = 0;
        for (int turn = 0; turn < 100_000; turn++) {
            int[] hand = solver.sampleRun(rng);
            while (true) {
                List<Turn.Outcome> outs = Turn.endStates(s, hand);
                Turn.Outcome o = (player == 0 ? first : second).pick(outs, rng);
                if (o.state().iWon()) return player;
                if (o.bonusRolls() > 0) {
                    hand = Turn.hand(o.remaining().stream().mapToInt(Integer::intValue).toArray());
                    for (int k = 0; k < o.bonusRolls(); k++) {
                        int[] stuff = solver.sampleRun(rng);
                        for (int i = 0; i < hand.length; i++) hand[i] += stuff[i];
                    }
                    s = o.state();
                } else {
                    s = o.state().flip();
                    player ^= 1;
                    break;
                }
            }
        }
        throw new IllegalStateException("game did not finish");
    }


    public static void main(String[] args) {
        GameState start = one(0, 0, false, false);

        System.out.println("finding positions...");
        long t0 = System.currentTimeMillis();
        Solver solver = new Solver(start, MAX_EXTRAS);
        long t1 = System.currentTimeMillis();
        System.out.printf("%d positions, %d bonus nodes, %.1f s%n%n",
                solver.numStates(), solver.numBonusNodes(), (t1 - t0) / 1000.0);

        System.out.println("solving...");
        int sweeps = solver.solve(1e-9, 1000, true);
        long t2 = System.currentTimeMillis();
        System.out.printf("%d sweeps, %.1f s%n%n", sweeps, (t2 - t1) / 1000.0);

        double v0 = solver.value(start);
        System.out.printf("first-player win chance: %.6f%n%n", v0);

        // solution checks
        GameState nearHome = one(79, 0, true, true);
        check("check 1 - position 79 found", solver.knows(nearHome), "");
        if (solver.knows(nearHome)) {
            double v = solver.value(nearHome);
            check("check 2: win chance >= 1/6",
                    v >= 1.0 / 6 - 1e-9, String.format("%.4f", v));
        }

        GameState a = one(70, 30, true, false), b = one(40, 30, true, false);
        if (solver.knows(a) && solver.knows(b))
            check("check 3 - 70 better than 40",
                    solver.value(a) > solver.value(b),
                    String.format("%.4f vs %.4f", solver.value(a), solver.value(b)));

        Policy optimal = (outs, rng) -> {
            Turn.Outcome bestO = outs.get(0);
            double bestV = -1;
            for (Turn.Outcome o : outs) {
                double v = solver.outcomeValue(o);
                if (v > bestV) { bestV = v; bestO = o; }
            }
            return bestO;
        };
        Policy random = (outs, rng) -> outs.get(rng.nextInt(outs.size()));

        final int GAMES = 100_000;
        Random rng = new Random(2026);
        int firstWins = 0;
        for (int g = 0; g < GAMES; g++) if (playGame(solver, start, optimal, optimal, rng) == 0) firstWins++;
        double rate = (double) firstWins / GAMES;
        double sigma = Math.sqrt(v0 * (1 - v0) / GAMES);
        check(String.format("check 4: %,d games vs solver", GAMES),
                Math.abs(rate - v0) < 4 * sigma,
                String.format("sim %.4f, solver %.4f, gap limit %.4f", rate, v0, 4 * sigma));

        int vsRandom = 0;
        for (int g = 0; g < GAMES; g++) if (playGame(solver, start, optimal, random, rng) == 0) vsRandom++;
        double rateR = (double) vsRandom / GAMES;
        check("check 5 - optimal beats random", rateR > v0,
                String.format("win rate %.4f", rateR));

        System.out.println();
        System.out.println(failures == 0 ? "all passed" : failures + " failed");
    }
}