/**
 * two-piece dayaikattai position from the current player's side
 * each player's pieces in their own square numbering
 * interchangeable pieces sorted within each pair
 */
public final class GameState {

    public final int my0, my1;          // my numbering, first piece <= second piece
    public final int opp0, opp1;        // opponent numbering, first piece <= second piece
    public final boolean myUnlocked;   // capture completed, movement past 60 allowed
    public final boolean oppUnlocked;
    public final boolean myStarted;    // first entry completed, entry with a 5 allowed
    public final boolean oppStarted;

    public GameState(int a, int b, int c, int d,
                     boolean myUnlocked, boolean oppUnlocked,
                     boolean myStarted, boolean oppStarted) {
        this.my0 = Math.min(a, b);
        this.my1 = Math.max(a, b);
        this.opp0 = Math.min(c, d);
        this.opp1 = Math.max(c, d);
        this.myUnlocked = myUnlocked;
        this.oppUnlocked = oppUnlocked;
        this.myStarted = myStarted;
        this.oppStarted = oppStarted;
    }



    /** all four pieces in start */
    public static GameState initial() {
        return new GameState(0, 0, 0, 0, false, false, false, false);
    }

    /** same position from the other player's side */
    public GameState flip() {
        return new GameState(opp0, opp1, my0, my1, oppUnlocked, myUnlocked, oppStarted, myStarted);
    }





    public boolean iWon() {
        return my0 == Board.CENTER && my1 == Board.CENTER;
    }


    public boolean oppWon() {
        return opp0 == Board.CENTER && opp1 == Board.CENTER;
    }




    /** opponent piece count on my square */
    public int oppPiecesOn(int myX) {
        int theirX = Board.toOpponent(myX);
        if (theirX == Board.NONE) {
            return 0;
        }
        return (opp0 == theirX ? 1 : 0) + (opp1 == theirX ? 1 : 0);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof GameState)) {
            return false;
        }
        GameState s = (GameState) o;
        return my0 == s.my0 && my1 == s.my1 && opp0 == s.opp0 && opp1 == s.opp1
                && myUnlocked == s.myUnlocked && oppUnlocked == s.oppUnlocked
                && myStarted == s.myStarted && oppStarted == s.oppStarted;
    }



    @Override
    public int hashCode() {
        int data = my0;
        data = data * 81 + my1;
        data = data * 81 + opp0;
        data = data * 81 + opp1;
        data = data * 16 + (myUnlocked ? 8 : 0) + (oppUnlocked ? 4 : 0)
                + (myStarted ? 2 : 0) + (oppStarted ? 1 : 0);
        return data;
    }


    @Override
    public String toString() {
        return String.format("me[%d,%d]%s%s opp[%d,%d]%s%s",
                my0, my1, myUnlocked ? " unlocked" : "", myStarted ? "" : " unstarted",
                opp0, opp1, oppUnlocked ? " unlocked" : "", oppStarted ? "" : " unstarted");
    }
}