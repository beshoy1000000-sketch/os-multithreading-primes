public class Primes {
    static final int N = 10_000_000;

    static boolean isPrime(int n) {
        if (n < 2) return false;
        if (n % 2 == 0) return n == 2;
        for (int i = 3; i * i <= n; i += 2)
            if (n % i == 0) return false;
        return true;
    }

    static long run(int T) throws Exception {
        long total = 1;                             // العدد 2
        if (T == 0) {                               // sequential
            for (int i = 3; i <= N; i += 2) if (isPrime(i)) total++;
            return total;
        }
        long[] counts = new long[T];                // كل thread بيكتب في خانته
        Thread[] th = new Thread[T];
        for (int t = 0; t < T; t++) {
            final int id = t;
            th[t] = new Thread(() -> {
                long c = 0;
                for (int i = 3 + 2 * id; i <= N; i += 2 * T)
                    if (isPrime(i)) c++;
                counts[id] = c;
            });
            th[t].start();
        }
        for (int t = 0; t < T; t++) { th[t].join(); total += counts[t]; }
        return total;
    }

    public static void main(String[] args) throws Exception {
        int T = args.length > 0 ? Integer.parseInt(args[0]) : 0;
        run(T);                                     // JIT warm-up
        double sum = 0; long r = 0;
        for (int k = 0; k < 5; k++) {
            long s = System.nanoTime();
            r = run(T);
            sum += (System.nanoTime() - s) / 1e9;
        }
        System.out.printf("Threads=%d Primes=%d AvgTime=%.3f s%n", T, r, sum / 5);
    }
}