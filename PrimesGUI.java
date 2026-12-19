import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.*;

public class PrimesGUI extends JFrame {
    static final int N = 10_000_000;
    static final long EXPECTED_PRIMES = 664_579;

    static boolean isPrime(int n) {
        if (n < 2) return false;
        if (n % 2 == 0) return n == 2;
        for (int i = 3; i * i <= n; i += 2)
            if (n % i == 0) return false;
        return true;
    }

    static long runJava(int T) throws Exception {
        long total = 1;                             // العدد 2
        if (T == 0) {
            for (int i = 3; i <= N; i += 2) if (isPrime(i)) total++;
            return total;
        }
        long[] counts = new long[T];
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

    static class Result {
        String lang;
        int threads;
        long primes;
        double avg;
        double speedup = -1;
        double efficiency = -1;
    }

    private final Map<String, Double> seqTime = new HashMap<>();
    private final List<Result> results = new ArrayList<>();
    private boolean running = false;

    private final JTextField tfThreads = new JTextField("4", 5);
    private final JTextArea output = new JTextArea();
    private final JLabel status = new JLabel("Ready");
    private final TimeChart timeChart = new TimeChart();
    private final SpeedupChart speedupChart = new SpeedupChart();

    public PrimesGUI() {
        super("Primes Multithreading Benchmark - Java & C");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout(8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Threads:"));
        top.add(tfThreads);
        top.add(new JLabel("(0 = sequential)  "));
        JButton bJava = new JButton("Run Java");
        JButton bC = new JButton("Run C");
        JButton bClear = new JButton("Clear");
        top.add(bJava);
        top.add(bC);
        top.add(bClear);
        add(top, BorderLayout.NORTH);

        output.setEditable(false);
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        output.setText(
                "How to use:\n" +
                "  - Enter Threads (2, 4, 8, 12...) and click 'Run Java' or 'Run C'.\n" +
                "  - The sequential baseline (T=0) will be run automatically the first time for each language.\n" +
                "  - Speedup and efficiency are computed against each language's own baseline.\n\n");

        JScrollPane sp = new JScrollPane(output);
        sp.setBorder(BorderFactory.createTitledBorder("Results"));

        JPanel charts = new JPanel(new GridLayout(1, 2, 8, 8));
        charts.add(timeChart);
        charts.add(speedupChart);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, sp, charts);
        split.setResizeWeight(0.35);
        add(split, BorderLayout.CENTER);

        status.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        add(status, BorderLayout.SOUTH);

        bJava.addActionListener(e -> {
            Integer t = parseThreads();
            if (t == null) return;
            if (t > 0 && !seqTime.containsKey("Java")) {
                runBenchmark("Java", 0, () -> runBenchmark("Java", t, null));
            } else {
                runBenchmark("Java", t, null);
            }
        });
        bC.addActionListener(e -> {
            Integer t = parseThreads();
            if (t == null) return;
            if (t > 0 && !seqTime.containsKey("C")) {
                runBenchmark("C", 0, () -> runBenchmark("C", t, null));
            } else {
                runBenchmark("C", t, null);
            }
        });
        bClear.addActionListener(e -> {
            results.clear();
            seqTime.clear();
            output.setText("");
            timeChart.repaint();
            speedupChart.repaint();
            status.setText("Cleared");
        });
    }

    private Integer parseThreads() {
        try {
            int t = Integer.parseInt(tfThreads.getText().trim());
            if (t < 0 || t > 64) throw new NumberFormatException();
            return t;
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                    "Enter a number between 0 and 64 (0 = sequential).");
            return null;
        }
    }

    private void runBenchmark(String lang, int T, Runnable onDone) {
        if (running) return;
        running = true;
        status.setText("Running " + lang + " with T=" + T + " ...");
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<Result, Void>() {
            @Override protected Result doInBackground() throws Exception {
                return "Java".equals(lang) ? benchmarkJava(T) : benchmarkC(T);
            }
            @Override protected void done() {
                running = false;
                setCursor(Cursor.getDefaultCursor());
                try {
                    Result r = get();
                    recordResult(r);
                    status.setText(String.format(Locale.US,
                            "Done: %s T=%d  avg=%.4f s", r.lang, r.threads, r.avg));
                    if (onDone != null) onDone.run();
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    output.append("ERROR: " + cause.getMessage() + "\n");
                    status.setText("Error");
                    JOptionPane.showMessageDialog(PrimesGUI.this,
                            String.valueOf(cause.getMessage()),
                            "Benchmark error", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private Result benchmarkJava(int T) throws Exception {
        runJava(T);
        double sum = 0;
        long r = 0;
        for (int k = 0; k < 5; k++) {
            long s = System.nanoTime();
            r = runJava(T);
            sum += (System.nanoTime() - s) / 1e9;
        }
        Result res = new Result();
        res.lang = "Java";
        res.threads = T;
        res.primes = r;
        res.avg = sum / 5.0;
        return res;
    }

    private Result benchmarkC(int T) throws Exception {
        File exe = findExe();
        if (exe == null)
            throw new IOException("primes.exe not found. Compile primes.c and keep primes.exe next to PrimesGUI.class.");
        ProcessBuilder pb = new ProcessBuilder(exe.getAbsolutePath(), String.valueOf(T));
        pb.redirectErrorStream(true);
        Process p = pb.start();
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        }
        int code = p.waitFor();
        if (code != 0)
            throw new IOException("primes.exe exited with code " + code + ": " + sb);
        Matcher m = Pattern.compile("Threads=(\\d+)\\s+Primes=(\\d+)\\s+AvgTime=([0-9.]+)")
                .matcher(sb.toString());
        if (!m.find())
            throw new IOException("Cannot parse C output: " + sb);
        Result res = new Result();
        res.lang = "C";
        res.threads = Integer.parseInt(m.group(1));
        res.primes = Long.parseLong(m.group(2));
        res.avg = Double.parseDouble(m.group(3));
        return res;
    }

    private File findExe() {
        List<File> dirs = new ArrayList<>();
        dirs.add(new File("."));
        try {
            File code = new File(PrimesGUI.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
            dirs.add(code.isDirectory() ? code : code.getParentFile());
        } catch (Exception ignored) {}
        for (File d : dirs) {
            for (String name : new String[]{"primes.exe", "primes"}) {
                File f = new File(d, name);
                if (f.isFile()) return f;
            }
        }
        return null;
    }

    private void recordResult(Result r) {
        if (r.threads == 0) {
            seqTime.put(r.lang, r.avg);
            r.speedup = 1.0;
            r.efficiency = 100.0;
        } else {
            Double base = seqTime.get(r.lang);
            if (base != null && base > 0) {
                r.speedup = base / r.avg;
                r.efficiency = r.speedup / r.threads * 100.0;
            }
        }
        results.removeIf(x -> x.lang.equals(r.lang) && x.threads == r.threads);
        results.add(r);

        boolean ok = (r.primes == EXPECTED_PRIMES);
        String label = (r.threads == 0) ? "Sequential" : (r.threads + " threads");
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "%-4s %-11s primes=%,d %s avg=%.4f s",
                r.lang, label, r.primes, ok ? "[OK]" : "[WRONG]", r.avg));
        if (r.speedup > 0)
            sb.append(String.format(Locale.US, "  speedup=%.2fx  eff=%.1f%%",
                    r.speedup, r.efficiency));
        output.append(sb.append('\n').toString());
        timeChart.repaint();
        speedupChart.repaint();
    }

    static abstract class ChartBase extends JPanel {
        protected int left = 60, right = 20, top = 25, bottom = 50;
        ChartBase(String title) {
            setBackground(Color.WHITE);
            setBorder(BorderFactory.createTitledBorder(title));
        }
    }

    class TimeChart extends ChartBase {
        TimeChart() { super("Execution time (s) vs threads"); }

        @Override protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int W = getWidth(), H = getHeight();
            int pw = W - left - right, ph = H - top - bottom;
            g.setColor(Color.DARK_GRAY);
            g.drawLine(left, top + ph, left + pw, top + ph);
            g.drawLine(left, top, left, top + ph);

            List<Result> rs = new ArrayList<>(results);
            if (rs.isEmpty()) {
                g.drawString("No data yet.", left + 10, top + 30);
                return;
            }
            TreeSet<Integer> cats = new TreeSet<>();
            for (Result r : rs) cats.add(r.threads == 0 ? 1 : r.threads);
            double maxV = 0;
            for (Result r : rs) maxV = Math.max(maxV, r.avg);
            for (double v : seqTime.values()) maxV = Math.max(maxV, v);
            if (maxV <= 0) maxV = 1;

            for (int i = 0; i <= 4; i++) {
                double v = maxV * i / 4.0;
                int y = top + ph - (int) (ph * i / 4.0);
                g.setColor(new Color(232, 232, 232));
                g.drawLine(left, y, left + pw, y);
                g.setColor(Color.DARK_GRAY);
                g.drawString(String.format(Locale.US, "%.2f", v), 6, y + 4);
            }

            drawBaseline(g, rs, pw, ph, maxV, "Java", new Color(210, 60, 60));
            drawBaseline(g, rs, pw, ph, maxV, "C", new Color(220, 130, 20));

            int nCat = cats.size();
            int catW = pw / Math.max(nCat, 1);
            int barW = Math.max(10, catW / 3);
            int idx = 0;
            boolean hasSeq = false;
            for (Result r : rs) if (r.threads == 0) hasSeq = true;

            for (int cat : cats) {
                int cx = left + idx * catW + catW / 2;
                drawBar(g, find(rs, "Java", cat), cx - barW - 2, top + ph, ph, maxV, barW,
                        new Color(70, 130, 200));
                drawBar(g, find(rs, "C", cat), cx + 2, top + ph, ph, maxV, barW,
                        new Color(240, 160, 60));
                g.setColor(Color.BLACK);
                String lab = (cat == 1 && hasSeq) ? "seq" : String.valueOf(cat);
                g.drawString(lab, cx - 8, top + ph + 18);
                idx++;
            }

            int lx = left + pw - 130, ly = top + 4;
            g.setColor(new Color(70, 130, 200));
            g.fillRect(lx, ly, 12, 12);
            g.setColor(Color.BLACK);
            g.drawString("Java", lx + 16, ly + 11);
            g.setColor(new Color(240, 160, 60));
            g.fillRect(lx + 64, ly, 12, 12);
            g.setColor(Color.BLACK);
            g.drawString("C", lx + 80, ly + 11);
        }

        private void drawBar(Graphics2D g, Result r, int x, int baseY, int ph,
                             double maxV, int barW, Color color) {
            if (r == null) return;
            int bh = (int) (ph * r.avg / maxV);
            g.setColor(color);
            g.fillRect(x, baseY - bh, barW, bh);
            g.setColor(Color.BLACK);
            g.drawRect(x, baseY - bh, barW, bh);
            g.drawString(String.format(Locale.US, "%.2f", r.avg), x, baseY - bh - 4);
        }

        private void drawBaseline(Graphics2D g, List<Result> rs, int pw, int ph,
                                  double maxV, String lang, Color c) {
            Double base = seqTime.get(lang);
            if (base == null) return;
            boolean anyMt = false;
            for (Result r : rs) if (r.lang.equals(lang) && r.threads > 0) anyMt = true;
            if (!anyMt) return;
            int y = top + ph - (int) (ph * base / maxV);
            g.setColor(c);
            Stroke old = g.getStroke();
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT,
                    BasicStroke.JOIN_BEVEL, 0, new float[]{6, 4}, 0));
            g.drawLine(left, y, left + pw, y);
            g.setStroke(old);
            g.drawString(lang + " seq", left + pw - 70, y - 4);
        }

        private Result find(List<Result> rs, String lang, int cat) {
            for (Result r : rs)
                if (r.lang.equals(lang) && (r.threads == 0 ? 1 : r.threads) == cat) return r;
            return null;
        }
    }

    class SpeedupChart extends ChartBase {
        SpeedupChart() { super("Speedup vs threads (dashed = ideal)"); }

        @Override protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int W = getWidth(), H = getHeight();
            int pw = W - left - right, ph = H - top - bottom;
            g.setColor(Color.DARK_GRAY);
            g.drawLine(left, top + ph, left + pw, top + ph);
            g.drawLine(left, top, left, top + ph);

            List<Result> mt = new ArrayList<>();
            for (Result r : results) if (r.threads > 0 && r.speedup > 0) mt.add(r);
            if (mt.isEmpty()) {
                g.drawString("Run sequential then multithreaded.", left + 10, top + 30);
                return;
            }
            TreeSet<Integer> cats = new TreeSet<>();
            double maxV = 1;
            for (Result r : mt) {
                cats.add(r.threads);
                maxV = Math.max(maxV, r.speedup);
            }
            maxV = Math.ceil(Math.max(maxV, cats.last()));

            for (int i = 0; i <= 4; i++) {
                double v = maxV * i / 4.0;
                int y = top + ph - (int) (ph * i / 4.0);
                g.setColor(new Color(232, 232, 232));
                g.drawLine(left, y, left + pw, y);
                g.setColor(Color.DARK_GRAY);
                g.drawString(String.format(Locale.US, "%.1f", v), 6, y + 4);
            }

            int nCat = cats.size();
            int catW = pw / Math.max(nCat, 1);
            int barW = Math.max(10, catW / 3);

            g.setColor(new Color(150, 150, 150));
            Stroke old = g.getStroke();
            g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT,
                    BasicStroke.JOIN_BEVEL, 0, new float[]{4, 3}, 0));
            int prevX = -1, prevY = -1, idx2 = 0;
            for (int cat : cats) {
                int cx = left + idx2 * catW + catW / 2;
                int cy = top + ph - (int) (ph * (double) cat / maxV);
                if (prevX >= 0) g.drawLine(prevX, prevY, cx, cy);
                prevX = cx; prevY = cy;
                idx2++;
            }
            g.setStroke(old);

            int idx = 0;
            for (int cat : cats) {
                int cx = left + idx * catW + catW / 2;
                for (String lang : new String[]{"Java", "C"}) {
                    Result rr = null;
                    for (Result r : mt)
                        if (r.lang.equals(lang) && r.threads == cat) rr = r;
                    if (rr == null) continue;
                    int bh = (int) (ph * rr.speedup / maxV);
                    int x = cx + (lang.equals("Java") ? -barW - 2 : 2);
                    g.setColor(lang.equals("Java") ? new Color(70, 130, 200) : new Color(240, 160, 60));
                    g.fillRect(x, top + ph - bh, barW, bh);
                    g.setColor(Color.BLACK);
                    g.drawRect(x, top + ph - bh, barW, bh);
                    g.drawString(String.format(Locale.US, "%.2f", rr.speedup), x, top + ph - bh - 4);
                }
                g.setColor(Color.BLACK);
                g.drawString(String.valueOf(cat), cx - 6, top + ph + 18);
                idx++;
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            PrimesGUI gui = new PrimesGUI();
            gui.setSize(1100, 750);
            gui.setLocationRelativeTo(null);
            gui.setVisible(true);
        });
    }
}