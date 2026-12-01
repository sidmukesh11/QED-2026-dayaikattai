import java.util.Random;

/**
 * full two-piece solve estimate from sampled positions in each layer
 * optional argument for the extra-throw cap, default 2
 */
public class TwoPieceEstimate {

    public static void main(String[] args) {
        int cap = args.length > 0 ? Integer.parseInt(args[0]) : 2;
        int cores = Runtime.getRuntime().availableProcessors();
        System.out.printf("cap %d, %d cores, max memory %.1f gb%n", cap, cores,
                Runtime.getRuntime().maxMemory() / 1e9);

        long t0 = System.currentTimeMillis();
        FastSolver solver = new FastSolver(cap, c -> true);
        System.out.printf("setup: %d positions, %.1f s%n%n", solver.numPositions(),
                (System.currentTimeMillis() - t0) / 1000.0);

        Random rng = new Random(1);
        final int SAMPLE = 2000;
        double totalSweep = 0;
        for (int L = 0; L < 3; L++) {
            int[] pos = solver.layer(L);
            int[] data = new int[SAMPLE];
            for (int i = 0; i < SAMPLE; i++) {
                data[i] = pos[rng.nextInt(pos.length)];
            }

            long a = System.nanoTime();
            for (int p : data) {
                solver.recompute(p);   // first pass, filling the pattern cache
            }
            long b = System.nanoTime();
            for (int p : data) {
                solver.recompute(p);   // second pass, patterns already cached
            }
            long c = System.nanoTime();

            double cold = (b - a) / 1e6 / SAMPLE;
            double warm = (c - b) / 1e6 / SAMPLE;
            double sweepMin = warm * pos.length / 1000 / 60 / cores;
            totalSweep += sweepMin;
            System.out.printf("layer %d: %d positions | first %.3f ms, cached %.3f ms per position"
                            + " | ~%.1f min/sweep on %d cores%n",
                    L, pos.length, cold, warm, sweepMin, cores);
        }

        System.out.printf("%n%d cached patterns, %.1f gb used%n", solver.numPatterns(),
                (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1e9);
        System.out.printf("all layers: ~%.1f min/sweep%n", totalSweep);
        System.out.println("one piece took about 130 sweeps; fewer expected per layer");
    }
}