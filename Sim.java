import java.util.List;
import java.util.Random;

/**
 * games with real dice and any number of pieces, no extra-throw cap
 */
public final class Sim {

    private Sim() {}



    /** packed hand from throws up to and including a 2, 3, or 4 */
    public static long throwRun(Random rng) {
        long h = 0;
        while (true) {
            int u = rng.nextInt(16), i = 0;
            while (u >= Dice.WAYS[i]) {
                u -= Dice.WAYS[i];
                i++;
            }
            h += 1L << (6 * i);
            if (!Dice.isExtra(Dice.VALUES[i])) {
                return h;
            }
        }
    }

    public static final int MAX_TURNS = 20000;





    /**
     * play from s until a win or the turn limit
     * negative hand for a fresh turn, otherwise the current packed hand
     * result: 1 for mover win, 0 for opponent win, 0.5 at the limit
     */
    public static double playFrom(Position s, long hand, Strategy mover, Strategy other, Random rng) {
        Strategy[] pol = {mover, other};
        int side = 0;
        if (hand < 0) {
            hand = throwRun(rng);
        }
        for (int turn = 0; turn < MAX_TURNS; turn++) {
            while (true) {
                NTurn.Outcome o = NTurn.choose(s, hand, pol[side], rng);
                if (o.state().iWon()) {
                    return side == 0 ? 1 : 0;
                }
                if (o.bonusRolls() > 0) {
                    hand = o.rest();
                    for (int k = 0; k < o.bonusRolls(); k++) {
                        hand += throwRun(rng);
                    }
                    s = o.state();
                } else {
                    s = o.state().flip();
                    side ^= 1;
                    hand = throwRun(rng);
                    break;
                }
            }
        }
        return 0.5;
    }


    /**
     * one random game from outcome o, both players using rollout
     * result from the outcome player's side, for averaging over many games
     */
    public static double playOutcome(NTurn.Outcome o, Strategy rollout, Random rng) {
        if (o.state().iWon()) {
            return 1;
        }
        if (o.bonusRolls() > 0) {
            long hand = o.rest();
            for (int k = 0; k < o.bonusRolls(); k++) {
                hand += throwRun(rng);
            }
            return playFrom(o.state(), hand, rollout, rollout, rng);
        }
        return 1 - playFrom(o.state().flip(), -1, rollout, rollout, rng);
    }
}