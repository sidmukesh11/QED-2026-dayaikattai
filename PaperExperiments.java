import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

/**
 * paper experiments
 * a: exact one-piece solution, capped at 4 extra throws
 * b: strategies against optimal play
 * c: optimal games and first-capture results
 * d: monte carlo estimates against exact values
 * e: safety games with 1-6 pieces and real dice
 */
public class PaperExperiments {

    interface Chooser {
        NTurn.Outcome choose(Position s, long hand, Random rng);
    }

    interface Runs {
        long next(Random rng);
    }

    static Solver solver;

    static Chooser of(Strategy st) {
        return (s, h, rng) -> NTurn.choose(s, h, st, rng);
    }



    /** exact optimal player for one piece */
    static final Chooser OPTIMAL = (s, h, rng) -> {
        NTurn.Outcome best = null;
        double bestV = -1;
        for (NTurn.Outcome o : NTurn.endStates(s, h)) {
            double v = exact(o);
            if (v > bestV) {
                bestV = v;
                best = o;
            }
        }
        return best;
    };

    /** exact one-piece outcome value */
    static double exact(NTurn.Outcome o) {
        Position p = o.state();
        GameState g = new GameState(p.my[0], Board.CENTER, p.opp[0], Board.CENTER,
                p.myUnlocked, p.oppUnlocked, p.myStarted, p.oppStarted);
        return solver.outcomeValue(new Turn.Outcome(g, o.remaining(), o.bonusRolls()));
    }





    static Runs capped() {
        return rng -> NTurn.pack(solver.sampleRun(rng));
    }

    static final Runs REAL = Sim::throwRun;


    /** game result: winner, first capturer (-1 if none), turns */
    static int[] game(int pieces, Chooser first, Chooser second, Runs runs, Random rng) {
        Position s = Position.initial(pieces);
        Chooser[] pol = {first, second};
        int side = 0, firstCap = -1;
        long hand = runs.next(rng);
        for (int turn = 1; turn <= Sim.MAX_TURNS; turn++) {
            while (true) {
                NTurn.Outcome o = pol[side].choose(s, hand, rng);
                if (o.state().iWon()) {
                    return new int[]{side, firstCap, turn};
                }
                if (o.bonusRolls() > 0) {
                    if (firstCap < 0) {
                        firstCap = side;
                    }
                    hand = o.rest();
                    for (int k = 0; k < o.bonusRolls(); k++) {
                        hand += runs.next(rng);
                    }
                    s = o.state();
                } else {
                    s = o.state().flip();
                    side ^= 1;
                    hand = runs.next(rng);
                    break;
                }
            }
        }
        return new int[]{-1, firstCap, Sim.MAX_TURNS};
    }




    static double se(double p, int n) {
        return Math.sqrt(p * (1 - p) / n);
    }

    public static void main(String[] args) {
        long t0 = System.currentTimeMillis();

        // a: exact solution
        System.out.println("a - one-piece solution");
        solver = new Solver(OnePieceSolve.one(0, 0, false, false), 4);
        int sweeps = solver.solve(1e-10, 1000, false);
        GameState start = OnePieceSolve.one(0, 0, false, false);
        System.out.printf("%d positions, %d sweeps, start value %.6f%n",
                solver.numStates(), sweeps, solver.value(start));

        int[][] probe = {{70, 30}, {40, 30}, {61, 50}, {58, 20}, {30, 58}};
        for (int[] pr : probe) {
            for (boolean mu : new boolean[]{false, true}) {
                GameState g = OnePieceSolve.one(pr[0], pr[1], mu, false);
                if (solver.knows(g)) {
                    System.out.printf("me %d (%s), opp %d (locked): %.4f%n",
                            pr[0], mu ? "unlocked" : "locked", pr[1], solver.value(g));
                }
            }
        }
        System.out.printf("%.0f s elapsed%n%n", (System.currentTimeMillis() - t0) / 1000.0);

        // b: strategies against optimal play
        System.out.println("b: strategies vs optimal, one piece, capped dice");
        final int GB = 20000;
        for (String name : Strategy.ALL) {
            Chooser st = of(Strategy.byName(name));
            AtomicInteger errors = new AtomicInteger();
            double wins = IntStream.range(0, GB).parallel().mapToDouble(g -> {
                Random rng = new Random(500000L + g);
                try {
                    int[] data = g % 2 == 0
                            ? game(1, OPTIMAL, st, capped(), rng)
                            : game(1, st, OPTIMAL, capped(), rng);
                    int stratSide = g % 2 == 0 ? 1 : 0;
                    return data[0] == stratSide ? 1 : 0;
                } catch (RuntimeException e) {
                    errors.incrementAndGet();
                    return 0;
                }
            }).sum();
            double p = wins / GB;
            System.out.printf("%-8s win rate %.2f%% +/- %.2f%%%s%n",
                    name, 100 * p, 200 * se(p, GB),
                    errors.get() > 0 ? " (" + errors.get() + " errors)" : "");
        }
        System.out.printf("%.0f s so far%n%n", (System.currentTimeMillis() - t0) / 1000.0);

        // c: optimal games
        System.out.println("c - optimal vs optimal, one piece");
        final int GC = 40000;
        int[][] res = new int[GC][];
        IntStream.range(0, GC).parallel().forEach(g -> {
            res[g] = game(1, OPTIMAL, OPTIMAL, capped(), new Random(900000L + g));
        });
        reportGames(res, 1);
        System.out.printf("%.0f s elapsed%n%n", (System.currentTimeMillis() - t0) / 1000.0);

        // d: monte carlo accuracy
        System.out.println("d: monte carlo vs exact, one piece");
        List<Position> dPos = new ArrayList<>();
        List<Long> dHand = new ArrayList<>();
        Random pick = new Random(42);
        Chooser safety = of(Strategy.byName("safety"));
        while (dPos.size() < 200) {
            Position s = Position.initial(1);
            int side = 0;
            long hand = capped().next(pick);
            game:
            for (int turn = 0; turn < 2000; turn++) {
                while (true) {
                    List<NTurn.Outcome> outs = NTurn.endStates(s, hand);
                    if (outs.size() >= 2 && pick.nextDouble() < 0.05 && dPos.size() < 200) {
                        dPos.add(s);
                        dHand.add(hand);
                    }
                    NTurn.Outcome o = safety.choose(s, hand, pick);
                    if (o.state().iWon()) {
                        break game;
                    }
                    if (o.bonusRolls() > 0) {
                        hand = o.rest();
                        for (int k = 0; k < o.bonusRolls(); k++) {
                            hand += capped().next(pick);
                        }
                        s = o.state();
                    } else {
                        s = o.state().flip();
                        side ^= 1;
                        hand = capped().next(pick);
                        break;
                    }
                }
            }
        }

        int nOut = 0;
        for (int i = 0; i < dPos.size(); i++) {
            nOut += NTurn.endStates(dPos.get(i), dHand.get(i)).size();
        }
        System.out.printf("%d decisions, %.1f options avg, 1000 rollouts each%n",
                dPos.size(), (double) nOut / dPos.size());

        for (String rollName : new String[]{"random", "safety"}) {
            Strategy roll = Strategy.byName(rollName);
            int agree = 0;
            double loss = 0, maxLoss = 0, absErr = 0;
            int nEst = 0;
            for (int i = 0; i < dPos.size(); i++) {
                List<NTurn.Outcome> outs = NTurn.endStates(dPos.get(i), dHand.get(i));
                double bestExact = -1, simBest = -1, exactOfSimPick = 0;
                for (int k = 0; k < outs.size(); k++) {
                    NTurn.Outcome o = outs.get(k);
                    double ex = exact(o);
                    final long stuff = 7000000L * (i + 1) + 10000L * k;
                    double est = IntStream.range(0, 1000).parallel()
                            .mapToDouble(g -> Sim.playOutcome(o, roll, new Random(stuff + g)))
                            .sum() / 1000;
                    absErr += Math.abs(est - ex);
                    nEst++;
                    bestExact = Math.max(bestExact, ex);
                    if (est > simBest) {
                        simBest = est;
                        exactOfSimPick = ex;
                    }
                }
                double l = bestExact - exactOfSimPick;
                if (l < 1e-9) {
                    agree++;
                }
                loss += l;
                maxLoss = Math.max(maxLoss, l);
            }
            System.out.printf(
                    "%s: optimal picks %.1f%%, avg loss %.3f%%, worst %.2f%%, avg error %.2f%%%n",
                    rollName, 100.0 * agree / dPos.size(), 100 * loss / dPos.size(),
                    100 * maxLoss, 100 * absErr / nEst);
        }
        System.out.printf("%.0f s so far%n%n", (System.currentTimeMillis() - t0) / 1000.0);

        // e: safety games with real dice
        System.out.println("e - safety vs safety, 1-6 pieces, real dice");
        int[] gamesE = {20000, 10000, 6000, 4000, 3000, 2000};
        Chooser saf = of(Strategy.byName("safety"));
        for (int n = 1; n <= 6; n++) {
            final int pieces = n;
            int[][] r = new int[gamesE[n - 1]][];
            IntStream.range(0, r.length).parallel().forEach(g -> {
                r[g] = game(pieces, saf, saf, REAL, new Random(1300000L * pieces + g));
            });
            reportGames(r, n);
        }
        System.out.printf("%.0f s total%n", (System.currentTimeMillis() - t0) / 1000.0);
    }



    static void reportGames(int[][] r, int pieces) {
        int n = r.length, firstWins = 0, capGames = 0, capWins = 0;
        long turns = 0;
        for (int[] thing : r) {
            if (thing[0] == 0) {
                firstWins++;
            }
            if (thing[1] >= 0) {
                capGames++;
                if (thing[0] == thing[1]) {
                    capWins++;
                }
            }
            turns += thing[2];
        }
        double pf = (double) firstWins / n;
        double pc = capGames == 0 ? 0 : (double) capWins / capGames;
        System.out.printf(
                "%d pieces, %d games | first wins %.2f%% +/- %.2f%% | capture games %.1f%% | first capturer wins %.2f%% +/- %.2f%% | avg turns %.1f%n",
                pieces, n, 100 * pf, 200 * se(pf, n), 100.0 * capGames / n,
                100 * pc, 200 * se(pc, Math.max(capGames, 1)), (double) turns / n);
    }
}