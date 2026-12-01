import java.util.Arrays;

/**
 * position with 1 to 6 pieces per player, from the current player's side
 * my pieces in my square numbers, opponent pieces in theirs, both sorted
 * square 0 for start, 80 for center
 */
public final class Position {

    public final int[] my, opp;
    public final boolean myUnlocked, oppUnlocked;   // capture made, movement past 60 allowed
    public final boolean myStarted, oppStarted;     // first piece entered, entry with a 5 allowed

    public Position(int[] my, int[] opp, boolean myUnlocked, boolean oppUnlocked,
                    boolean myStarted, boolean oppStarted) {
        this.my = my.clone();
        this.opp = opp.clone();
        Arrays.sort(this.my);
        Arrays.sort(this.opp);
        this.myUnlocked = myUnlocked;
        this.oppUnlocked = oppUnlocked;
        this.myStarted = myStarted;
        this.oppStarted = oppStarted;
    }



    /** n pieces each, all in start */
    public static Position initial(int n) {
        return new Position(new int[n], new int[n], false, false, false, false);
    }

    /** same position from the other side */
    public Position flip() {
        return new Position(opp, my, oppUnlocked, myUnlocked, oppStarted, myStarted);
    }





    public int pieces() {
        return my.length;
    }


    public boolean iWon() {
        return my[0] == Board.CENTER;   // back piece in sorted order
    }




    public boolean oppWon() {
        return opp[0] == Board.CENTER;
    }

    /** opponent piece count on my square */
    public int oppPiecesOn(int myX) {
        int t = Board.toOpponent(myX);
        if (t == Board.NONE) {
            return 0;
        }
        int stuff = 0;
        for (int y : opp) {
            if (y == t) {
                stuff++;
            }
        }
        return stuff;
    }



    /** conversion from the old two-piece state for comparisons */
    public static Position of(GameState g) {
        return new Position(new int[]{g.my0, g.my1}, new int[]{g.opp0, g.opp1},
                g.myUnlocked, g.oppUnlocked, g.myStarted, g.oppStarted);
    }


    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Position p)) {
            return false;
        }
        return myUnlocked == p.myUnlocked && oppUnlocked == p.oppUnlocked
                && myStarted == p.myStarted && oppStarted == p.oppStarted
                && Arrays.equals(my, p.my) && Arrays.equals(opp, p.opp);
    }





    @Override
    public int hashCode() {
        int data = Arrays.hashCode(my) * 31 + Arrays.hashCode(opp);
        return data * 16 + (myUnlocked ? 8 : 0) + (oppUnlocked ? 4 : 0)
                + (myStarted ? 2 : 0) + (oppStarted ? 1 : 0);
    }


    @Override
    public String toString() {
        return "me" + Arrays.toString(my) + (myUnlocked ? " unlocked" : "") + (myStarted ? "" : " unstarted")
                + " opp" + Arrays.toString(opp) + (oppUnlocked ? " unlocked" : "") + (oppStarted ? "" : " unstarted");
    }
}