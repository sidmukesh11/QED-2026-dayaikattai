import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * checks for the any-number-of-pieces code
 */
public class NTest {

    private static int failures = 0;

    private static void check(String name, boolean ok, Object data) {
        String stuff = String.valueOf(data);
        System.out.printf("%s %s%s%n", ok ? "pass" : "fail", name, stuff.isEmpty() ? "" : " (" + stuff + ")");
        if (!ok) failures++;
    }


    /** outcome text for comparing old and new results */
    private static String key(Position p, List<Integer> rest, int bonus) {
        return p + "|" + rest + "|" + bonus;
    }




    /** old-code position without the second piece, always on 80 */
    private static Position onePiece(GameState g) {
        return new Position(new int[]{g.my0}, new int[]{g.opp0}, g.myUnlocked, g.oppUnlocked, g.myStarted, g.oppStarted);
    }



    public static void main(String[] args) {
        List<Dice.Run> runs = Dice.enumerateRuns(4);
        Random rng = new Random(11);

        // two-piece comparison with old-code results on random positions and runs
        int tested = 0, bad = 0;
        String firstBad = "";
        while (tested < 20_000) {
            int m = rng.nextInt(Config.COUNT), o = rng.nextInt(Config.COUNT);
            if (!Config.compatible(m, o) || Config.finished(m) || Config.finished(o)) continue;
            GameState g = Config.state(m, o);
            Dice.Run run = runs.get(rng.nextInt(runs.size()));
            Set<String> want = new HashSet<>(), got = new HashSet<>();
            for (Turn.Outcome x : Turn.endStates(g, run.counts))
                want.add(key(Position.of(x.state()), x.remaining(), x.bonusRolls()));
            for (NTurn.Outcome x : NTurn.endStates(Position.of(g), NTurn.pack(run.counts)))
                got.add(key(x.state(), x.remaining(), x.bonusRolls()));
            if (!want.equals(got)) { bad++; if (firstBad.isEmpty()) firstBad = g + " run " + run.asList(); }
            tested++;
        }
        check("check 1 - two-piece match", bad == 0,
                bad == 0 ? "" : bad + " wrong, first: " + firstBad);

        // one-piece comparison with the second piece home in the old code
        tested = 0; bad = 0; firstBad = "";
        while (tested < 20_000) {
            int me = rng.nextInt(81), op = rng.nextInt(81);
            boolean mu = rng.nextBoolean(), ou = rng.nextBoolean();
            if (!mu && me > 60 && me != 80) continue;
            if (!ou && op > 60 && op != 80) continue;
            if (me == 80 || op == 80) continue;
            GameState g = new GameState(me, 80, op, 80, mu, ou, me != 0 || mu, true);
            if (Board.toOpponent(me) != Board.NONE && Board.toOpponent(me) == op) continue;
            Dice.Run run = runs.get(rng.nextInt(runs.size()));
            Set<String> want = new HashSet<>(), got = new HashSet<>();
            for (Turn.Outcome x : Turn.endStates(g, run.counts))
                want.add(key(onePiece(x.state()), x.remaining(), x.bonusRolls()));
            for (NTurn.Outcome x : NTurn.endStates(onePiece(g), NTurn.pack(run.counts)))
                got.add(key(x.state(), x.remaining(), x.bonusRolls()));
            if (!want.equals(got)) { bad++; if (firstBad.isEmpty()) firstBad = g + " run " + run.asList(); }
            tested++;
        }
        check("check 2: one piece", bad == 0,
                bad == 0 ? "" : bad + " wrong, first: " + firstBad);

        // six-piece rule checks
        List<NTurn.Outcome> out;

        out = NTurn.endStates(Position.initial(6), NTurn.hand(1, 5, 5, 3));
        check("check 3 - entry and move",
                out.size() == 1 && java.util.Arrays.equals(out.get(0).state().my, new int[]{0, 0, 0, 1, 1, 4}), out);

        out = NTurn.endStates(Position.initial(6), NTurn.hand(5, 3));
        check("check 4: no opening move",
                out.size() == 1 && out.get(0).remaining().equals(List.of(3, 5)), out);

        Position p = new Position(new int[]{0, 20, 30, 40, 50, 60}, new int[]{3, 3, 3, 4, 5, 6}, false, false, true, true);
        out = NTurn.endStates(p, NTurn.hand(1, 2));
        boolean entered = !out.isEmpty();
        for (NTurn.Outcome o : out) if (o.state().my[0] == 0) entered = false;   // nobody left in the start circle
        check("check 5 - forced entry", entered, out);

        // opponent stack of 3 on their 48, my 26; my piece on 20 with a throw of 6
        p = new Position(new int[]{20, 80, 80, 80, 80, 80}, new int[]{48, 48, 48, 2, 3, 4}, false, false, true, true);
        out = NTurn.endStates(p, NTurn.hand(6, 2));
        boolean three = false;
        for (NTurn.Outcome o : out)
            if (o.bonusRolls() == 3 && o.state().myUnlocked && o.state().opp[2] == 0 && o.state().opp[3] == 2) three = true;
        check("check 6: stack capture + 3 rolls", three, "");

        // my hill 19, their 55, held by the opponent
        p = new Position(new int[]{14, 80, 80}, new int[]{55, 2, 3}, false, false, true, true);
        out = NTurn.endStates(p, NTurn.hand(5));
        check("check 7 - blocked hill",
                out.size() == 1 && out.get(0).remaining().equals(List.of(5)), out);

        p = new Position(new int[]{77, 80, 80, 80, 80, 80}, new int[]{2, 3, 4, 5, 6, 0}, true, false, true, true);
        out = NTurn.endStates(p, NTurn.hand(3, 1));
        check("check 8: all six home",
                out.size() == 1 && out.get(0).state().iWon(), out);

        p = new Position(new int[]{20, 20, 20}, new int[]{2, 3, 4}, false, false, true, true);
        out = NTurn.endStates(p, NTurn.hand(2));
        check("check 9 - no duplicate moves",
                out.size() == 1 && java.util.Arrays.equals(out.get(0).state().my, new int[]{20, 20, 22}), out);

        Position thing = new Position(new int[]{5, 20, 0}, new int[]{48, 0, 9}, true, false, true, true);
        check("check 10: sorting and double flip",
                java.util.Arrays.equals(thing.my, new int[]{0, 5, 20}) && thing.flip().flip().equals(thing), thing);

        System.out.println();
        System.out.println(failures == 0 ? "all passed" : failures + " failed");
        if (failures > 0) System.exit(1);
    }
}