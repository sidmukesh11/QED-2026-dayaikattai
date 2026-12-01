import java.util.ArrayList;
import java.util.List;

/**
 * single-throw moves for any number of pieces
 */
public final class NMoves {

    private NMoves() {}

    public record Move(int throwValue, int from, int to, int captures, Position result) {}




    public static boolean canEnter(Position s, int t) {
        return s.my[0] == Board.START && (t == 1 || (t == 5 && s.myStarted));
    }


    /** legal moves from position s with throw t */
    public static List<Move> legalMoves(Position s, int t) {
        List<Move> moves = new ArrayList<>();
        if (s.iWon()) {
            return moves;
        }

        if (canEnter(s, t)) {
            int[] data = s.my.clone();
            data[0] = 1;
            moves.add(new Move(t, Board.START, 1, 0,
                    new Position(data, s.opp, s.myUnlocked, s.oppUnlocked, true, s.oppStarted)));
            return moves;
        }

        for (int i = 0; i < s.my.length; i++) {
            int from = s.my[i];
            if (from == Board.START || from == Board.CENTER) {
                continue;
            }
            if (i > 0 && s.my[i - 1] == from) {
                continue;   // duplicate move from the same square
            }

            int to = Board.destination(from, t, s.myUnlocked);
            if (to == Board.NONE) {
                continue;
            }
            int oppHere = s.oppPiecesOn(to);
            if (oppHere > 0 && Board.isHill(to)) {
                continue;   // hill held by the opponent
            }

            int[] my = s.my.clone();
            my[i] = to;
            int[] opp = s.opp;
            boolean unlocked = s.myUnlocked;
            if (oppHere > 0) {
                int theirTo = Board.toOpponent(to);
                opp = s.opp.clone();
                for (int j = 0; j < opp.length; j++) {
                    if (opp[j] == theirTo) {
                        opp[j] = Board.START;
                    }
                }
                unlocked = true;
            }
            moves.add(new Move(t, from, to, oppHere,
                    new Position(my, opp, unlocked, s.oppUnlocked, s.myStarted, s.oppStarted)));
        }
        return moves;
    }
}