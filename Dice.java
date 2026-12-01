import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * dayaikattai dice model from table 2
 */
public final class Dice {

    /** possible throw values in fixed order */
    public static final int[] VALUES = {1, 2, 3, 4, 5, 6, 12};

    /** ways out of 16 for each throw value */
    public static final int[] WAYS = {2, 3, 4, 3, 2, 1, 1};

    /** extra-throw indices for 1, 5, 6, 12 */
    public static final int[] EXTRA_IDX = {0, 4, 5, 6};

    /** terminal-throw indices for 2, 3, 4 */
    public static final int[] TERMINAL_IDX = {1, 2, 3};

    private Dice() {}



    /** throw index, or -1 for an invalid value */
    public static int indexOf(int value) {
        for (int i = 0; i < VALUES.length; i++) {
            if (VALUES[i] == value) {
                return i;
            }
        }
        return -1;
    }

    /** throw values earning another throw */
    public static boolean isExtra(int value) {
        return value == 1 || value == 5 || value == 6 || value == 12;
    }





    /** probability of one throw value */
    public static double throwProb(int value) {
        int i = indexOf(value);
        if (i < 0) {
            throw new IllegalArgumentException("invalid throw: " + value);
        }
        return WAYS[i] / 16.0;
    }

    /**
     * run counts by throw index
     * probability as numerator divided by 16 to the run length
     */
    public static final class Run {
        public final int[] counts;
        public final int length;
        public final long numerator;
        public final double prob;

        Run(int[] counts, long numerator) {
            this.counts = counts;
            int stuff = 0;
            for (int c : counts) {
                stuff += c;
            }
            this.length = stuff;
            this.numerator = numerator;
            this.prob = numerator / Math.pow(16, stuff);
        }


        /** total movement with every throw used */
        public int total() {
            int data = 0;
            for (int i = 0; i < VALUES.length; i++) {
                data += counts[i] * VALUES[i];
            }
            return data;
        }




        /** sorted throw values */
        public List<Integer> asList() {
            List<Integer> out = new ArrayList<>();
            for (int i = 0; i < VALUES.length; i++) {
                for (int k = 0; k < counts[i]; k++) {
                    out.add(VALUES[i]);
                }
            }
            Collections.sort(out);
            return out;
        }



        @Override
        public String toString() {
            return asList() + " p=" + numerator + "/16^" + length;
        }
    }


    /**
     * all runs up to the extra-throw cap
     * multinomial counts for extra-throw orders, terminal throw always last
     */
    public static List<Run> enumerateRuns(int maxExtras) {
        // exact numerators limited to 15 throws to avoid long overflow
        if (maxExtras < 0 || maxExtras > 14) {
            throw new IllegalArgumentException("extra-throw cap must be 0-14");
        }
        List<Run> runs = new ArrayList<>();
        for (int n = 0; n <= maxExtras; n++) {
            for (int a = 0; a <= n; a++) {
                for (int b = 0; a + b <= n; b++) {
                    for (int c = 0; a + b + c <= n; c++) {
                        int d = n - a - b - c;
                        long orders = multinomial(n, a, b, c, d);
                        long extraWays = orders * pow(2, a) * pow(2, b);   // one way each for 6 and 12
                        for (int t : TERMINAL_IDX) {
                            int[] counts = new int[VALUES.length];
                            counts[0] = a;   // ones
                            counts[4] = b;   // fives
                            counts[5] = c;   // sixes
                            counts[6] = d;   // twelves
                            counts[t] = 1;   // terminal throw
                            runs.add(new Run(counts, extraWays * WAYS[t]));
                        }
                    }
                }
            }
        }
        return runs;
    }





    /** probability beyond the extra-throw cap: (6/16)^(cap+1) */
    public static double tailProb(int maxExtras) {
        return Math.pow(6.0 / 16.0, maxExtras + 1);
    }

    private static long multinomial(int n, int... parts) {
        long result = 1;
        int remaining = n;
        for (int k : parts) {
            result *= binomial(remaining, k);
            remaining -= k;
        }
        return result;
    }




    private static long binomial(int n, int k) {
        long r = 1;
        for (int i = 1; i <= k; i++) {
            r = r * (n - k + i) / i;
        }
        return r;
    }


    private static long pow(long base, int exp) {
        long thing = 1;
        for (int i = 0; i < exp; i++) {
            thing *= base;
        }
        return thing;
    }



    /** throw distribution and run summaries at several caps */
    public static void main(String[] args) {
        System.out.println("throw odds:");
        for (int v : VALUES) {
            System.out.printf("%2d: %d/16%n", v, WAYS[indexOf(v)]);
        }
        System.out.println();

        System.out.printf("%-10s %-10s %-22s %-14s %-14s%n",
                "cap", "runs", "probability", "missing", "avg throws");
        for (int cap : new int[]{2, 4, 6, 8, 10, 14}) {
            List<Run> runs = enumerateRuns(cap);
            double total = 0, avgLen = 0;
            for (Run r : runs) {
                total += r.prob;
                avgLen += r.prob * r.length;
            }
            System.out.printf("%-10d %-10d %-22.15f %-14.3e %-14.6f%n",
                    cap, runs.size(), total, tailProb(cap), avgLen / total);
        }

        System.out.println();
        System.out.println("runs with up to 1 extra:");
        for (Run r : enumerateRuns(1)) {
            System.out.println(r);
        }
    }
}