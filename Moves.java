import java.util.ArrayList;
import java.util.List;

/**
 * single-throw moves for the current player
 * throw order, maximum play, and bonus rolls handled separately
 */
public final class Moves {

    private Moves() {}



    /** result of one throw */
    public static final class Move {
        public final int throwValue;
        public final int from;          // previous square, 0 for entry from start
        public final int to;            // landing square
        public final int captures;      // opponent pieces returned to start, bonus rolls earned
        public final GameState result;  // position from the mover's side

        Move(int throwValue, int from, int to, int captures, GameState result) {
            this.throwValue = throwValue;
            this.from = from;
            this.to = to;
            this.captures = captures;
            this.result = result;
        }


        @Override
        public String toString() {
            String stuff = from == Board.START ? "enter" : from + "->" + to;
            return throwValue + ": " + stuff + (captures > 0 ? " (capture " + captures + ")" : "");
        }
    }





    /** entry availability for throw t in state s */
    public static boolean canEnter(GameState s, int t) {
        boolean pieceWaiting = s.my0 == Board.START;   // lowest piece first in sorted order
        if (!pieceWaiting) {
            return false;
        }
        return t == 1 || (t == 5 && s.myStarted);
    }



    /** legal moves for throw t */
    public static List<Move> legalMoves(GameState s, int t) {
        List<Move> moves = new ArrayList<>();
        if (s.iWon()) {
            return moves;
        }

        // forced entry when available
        if (canEnter(s, t)) {
            GameState next = new GameState(Board.START + 1, s.my1, s.opp0, s.opp1,
                    s.myUnlocked, s.oppUnlocked, true, s.oppStarted);
            moves.add(new Move(t, Board.START, 1, 0, next));
            return moves;
        }

        // movement of pieces already on the board
        int[] data = {s.my0, s.my1};
        for (int i = 0; i < 2; i++) {
            int from = data[i];
            if (from == Board.START || from == Board.CENTER) {
                continue;
            }
            if (i == 1 && data[1] == data[0]) {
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

            int other = data[1 - i];
            int o0 = s.opp0, o1 = s.opp1;
            boolean unlocked = s.myUnlocked;
            if (oppHere > 0) {
                // capture of every opponent piece on the landing square
                int theirTo = Board.toOpponent(to);
                if (o0 == theirTo) {
                    o0 = Board.START;
                }
                if (o1 == theirTo) {
                    o1 = Board.START;
                }
                unlocked = true;
            }
            GameState next = new GameState(to, other, o0, o1, unlocked, s.oppUnlocked, s.myStarted, s.oppStarted);
            moves.add(new Move(t, from, to, oppHere, next));
        }
        return moves;
    }
}