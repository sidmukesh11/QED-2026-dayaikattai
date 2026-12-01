import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * round-robin games between all strategies, alternating the first player
 * arguments: pieces, games per pairing, optional strategy names
 * win-rate table, ranking, and csv output
 */
public class Tournament {

    public static void main(String[] args) throws IOException {
        int pieces = args.length > 0 ? Integer.parseInt(args[0]) : 2;
        int games = args.length > 1 ? Integer.parseInt(args[1]) : 2000;
        String[] names = args.length > 2 ? java.util.Arrays.copyOfRange(args, 2, args.length) : Strategy.ALL;
        int n = names.length;
        Strategy[] st = new Strategy[n];
        for (int i = 0; i < n; i++) {
            st[i] = Strategy.byName(names[i]);
        }

        System.out.printf("%d pieces, %d games per pair, %d cores%n%n",
                pieces, games, Runtime.getRuntime().availableProcessors());

        double[][] rate = new double[n][n];
        long start = System.nanoTime();
        long totalGames = 0;
        for (int i = 0; i < n; i++) {
            rate[i][i] = Double.NaN;
            for (int j = i + 1; j < n; j++) {
                final int a = i, b = j;
                long seed = 1000L * i + j;
                double aWins = IntStream.range(0, games).parallel().mapToDouble(g -> {
                    Random rng = new Random(seed * 1000003L + g);
                    Position p = Position.initial(pieces);
                    if (g % 2 == 0) {
                        return Sim.playFrom(p, -1, st[a], st[b], rng);   // a first
                    }
                    return 1 - Sim.playFrom(p, -1, st[b], st[a], rng);   // b first
                }).sum();
                rate[i][j] = aWins / games;
                rate[j][i] = 1 - rate[i][j];
                totalGames += games;
                System.out.printf("%-8s vs %-8s %.1f%%%n", names[i], names[j], 100 * rate[i][j]);
            }
        }
        double secs = (System.nanoTime() - start) / 1e9;

        // win-rate table
        double se = 100 * Math.sqrt(0.25 / games);
        System.out.printf("%nrow wins vs column, about +/- %.1f%%%n%n", 2 * se);
        System.out.printf("%-9s", "");
        for (String s : names) {
            System.out.printf("%9s", s);
        }
        System.out.println();
        for (int i = 0; i < n; i++) {
            System.out.printf("%-9s", names[i]);
            for (int j = 0; j < n; j++) {
                System.out.printf("%9s", i == j ? "-" : String.format("%.1f%%", 100 * rate[i][j]));
            }
            System.out.println();
        }

        // ranking by average win rate
        Integer[] order = new Integer[n];
        double[] avg = new double[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
            for (int j = 0; j < n; j++) {
                if (i != j) {
                    avg[i] += rate[i][j] / (n - 1);
                }
            }
        }
        java.util.Arrays.sort(order, (x, y) -> Double.compare(avg[y], avg[x]));
        System.out.println("\nranking by avg win rate:");
        for (int k = 0; k < n; k++) {
            System.out.printf("%d. %-8s %.1f%%%n", k + 1, names[order[k]], 100 * avg[order[k]]);
        }

        System.out.printf("%n%d games, %.1f s, %.2f ms/game parallel%n",
                totalGames, secs, 1000 * secs / totalGames);

        // csv output
        String file = "tournament_" + pieces + "pieces.csv";
        try (PrintWriter w = new PrintWriter(new FileWriter(file))) {
            w.print("row vs column");
            for (String s : names) {
                w.print("," + s);
            }
            w.println();
            for (int i = 0; i < n; i++) {
                w.print(names[i]);
                for (int j = 0; j < n; j++) {
                    w.print("," + (i == j ? "" : String.format("%.4f", rate[i][j])));
                }
                w.println();
            }
        }
        System.out.println("saved " + file);
    }
}