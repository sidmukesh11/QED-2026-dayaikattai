import java.util.Random;
import java.util.stream.IntStream;

/**
 * game timings for 1 to 6 pieces
 * optional argument for games per piece count
 */
public class Timing {

    public static void main(String[] args) {
        int games = args.length > 0 ? Integer.parseInt(args[0]) : 400;
        int cores = Runtime.getRuntime().availableProcessors();
        Strategy a = Strategy.byName("phase"), b = Strategy.byName("hills");
        System.out.printf("phase vs hills, %d games each, %d cores%n%n", games, cores);
        System.out.printf("%-7s %-16s %-22s %s%n",
                "pieces", "ms/game x cores", "ms/game parallel", "first wins");

        for (int n = 1; n <= 6; n++) {
            final int pieces = n;

            // compiler warmup before timing
            IntStream.range(0, games).parallel().forEach(g -> {
                Sim.playFrom(Position.initial(pieces), -1, a, b, new Random(g));
            });

            long t0 = System.nanoTime();
            double firstWins = IntStream.range(0, games).parallel().mapToDouble(g -> {
                Random rng = new Random(99000L + g);
                return g % 2 == 0
                        ? Sim.playFrom(Position.initial(pieces), -1, a, b, rng)
                        : Sim.playFrom(Position.initial(pieces), -1, b, a, rng);
            }).sum();
            double wall = (System.nanoTime() - t0) / 1e6 / games;
            System.out.printf("%-7d %-16.2f %-22.2f %.1f%%%n",
                    n, wall * cores, wall, 100 * firstWins / games);
        }

        System.out.println("\nparallel time = elapsed time per game");
        System.out.println("core-scaled time = parallel time x cores");
    }
}