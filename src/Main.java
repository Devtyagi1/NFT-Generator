import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;

public class Main extends JFrame {
    private final JTextField assetsField = new JTextField("assets", 28);
    private final JTextField outputField = new JTextField("output", 28);
    private final JSpinner countSpinner = new JSpinner(new SpinnerNumberModel(10, 1, 10000, 1));
    private final JTextArea log = new JTextArea(12, 60);

    public Main() {
        super("Java NFT Art Generator");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(720, 540);
        setLocationRelativeTo(null);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(7, 7, 7, 7);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridx = 0; c.gridy = 0;
        form.add(new JLabel("Assets folder:"), c);
        c.gridx = 1; c.weightx = 1;
        form.add(assetsField, c);
        c.gridx = 2; c.weightx = 0;
        JButton browseAssets = new JButton("Browse");
        form.add(browseAssets, c);

        c.gridx = 0; c.gridy = 1;
        form.add(new JLabel("Output folder:"), c);
        c.gridx = 1; c.weightx = 1;
        form.add(outputField, c);
        c.gridx = 2; c.weightx = 0;
        JButton browseOutput = new JButton("Browse");
        form.add(browseOutput, c);

        c.gridx = 0; c.gridy = 2;
        form.add(new JLabel("Number of NFTs:"), c);
        c.gridx = 1;
        form.add(countSpinner, c);

        JButton generate = new JButton("Generate NFT Collection");
        c.gridx = 1; c.gridy = 3;
        form.add(generate, c);

        log.setEditable(false);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        add(form, BorderLayout.NORTH);
        add(new JScrollPane(log), BorderLayout.CENTER);

        browseAssets.addActionListener(e -> chooseFolder(assetsField));
        browseOutput.addActionListener(e -> chooseFolder(outputField));
        generate.addActionListener(e -> generateCollection());
        append("Welcome! Put transparent PNG trait images into one subfolder per layer.");
        append("Example layers: Background, Character, Eyes, Clothes, Accessories.");
        append("The order in layers.txt controls how images are drawn (top to bottom).");
    }

    private void chooseFolder(JTextField target) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            target.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void append(String message) {
        log.append(message + System.lineSeparator());
        log.setCaretPosition(log.getDocument().getLength());
    }

    private void generateCollection() {
        Path assets = Paths.get(assetsField.getText().trim()).toAbsolutePath();
        Path output = Paths.get(outputField.getText().trim()).toAbsolutePath();
        int count = (Integer) countSpinner.getValue();

        try {
            List<Layer> layers = loadLayers(assets);
            if (layers.isEmpty()) throw new IOException("No image layer folders found in: " + assets);
            long possible = 1;
            for (Layer layer : layers) {
                if (layer.traits.isEmpty()) throw new IOException("No supported images in layer: " + layer.name);
                possible = Math.min(Long.MAX_VALUE, possible * layer.traits.size());
            }
            if (count > possible) {
                throw new IOException("Only " + possible + " unique combinations are possible, but you requested " + count + ".");
            }
            Files.createDirectories(output);
            Set<String> used = new HashSet<>();
            Random random = new Random();
            append("Found " + layers.size() + " layers. Maximum combinations: " + possible);
            append("Generating " + count + " NFTs...");

            for (int i = 1; i <= count; i++) {
                List<Trait> chosen = chooseUnique(layers, used, random);
                BufferedImage artwork = compose(chosen);
                String id = String.format("%04d", i);
                Path imagePath = output.resolve(id + ".png");
                Path metadataPath = output.resolve(id + ".json");
                ImageIO.write(artwork, "png", imagePath.toFile());
                writeMetadata(metadataPath, id, imagePath.getFileName().toString(), chosen);
                append("Created NFT #" + id + " | " + traitSummary(chosen));
            }
            append("Done! PNG images and JSON metadata saved in: " + output);
            JOptionPane.showMessageDialog(this,
                    "Generated " + count + " unique NFTs successfully.\\nOutput: " + output,
                    "Generation complete", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            append("ERROR: " + ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Generation error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private List<Layer> loadLayers(Path assets) throws IOException {
        if (!Files.isDirectory(assets)) throw new IOException("Assets folder does not exist: " + assets);
        List<String> order = new ArrayList<>();
        Path orderFile = assets.resolve("layers.txt");
        if (Files.exists(orderFile)) {
            for (String line : Files.readAllLines(orderFile, StandardCharsets.UTF_8)) {
                String value = line.trim();
                if (!value.isEmpty() && !value.startsWith("#")) order.add(value);
            }
        }

        List<Path> dirs = new ArrayList<>();
        try (var stream = Files.list(assets)) {
            stream.filter(Files::isDirectory).forEach(dirs::add);
        }
        dirs.sort(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)));

        if (!order.isEmpty()) {
            Map<String, Path> byName = new HashMap<>();
            for (Path dir : dirs) byName.put(dir.getFileName().toString().toLowerCase(Locale.ROOT), dir);
            List<Path> ordered = new ArrayList<>();
            for (String name : order) {
                Path found = byName.remove(name.toLowerCase(Locale.ROOT));
                if (found == null) throw new IOException("Layer listed in layers.txt was not found: " + name);
                ordered.add(found);
            }
            ordered.addAll(byName.values());
            dirs = ordered;
        }

        List<Layer> layers = new ArrayList<>();
        for (Path dir : dirs) {
            List<Trait> traits = new ArrayList<>();
            try (var stream = Files.list(dir)) {
                for (Path file : stream.filter(Files::isRegularFile).sorted().toList()) {
                    String filename = file.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (!(filename.endsWith(".png") || filename.endsWith(".jpg") ||
                            filename.endsWith(".jpeg") || filename.endsWith(".gif"))) continue;
                    BufferedImage image = ImageIO.read(file.toFile());
                    if (image == null) continue;
                    traits.add(new Trait(dir.getFileName().toString(),
                            removeExtension(file.getFileName().toString()),
                            parseWeight(file.getFileName().toString()), image));
                }
            }
            if (!traits.isEmpty()) layers.add(new Layer(dir.getFileName().toString(), traits));
        }
        return layers;
    }

    private List<Trait> chooseUnique(List<Layer> layers, Set<String> used, Random random) throws IOException {
        // Random retries are quick for normal collection sizes. A bounded fallback prevents an endless loop.
        for (int attempt = 0; attempt < 10000; attempt++) {
            List<Trait> chosen = new ArrayList<>();
            for (Layer layer : layers) chosen.add(weightedChoice(layer.traits, random));
            String key = combinationKey(chosen);
            if (used.add(key)) return chosen;
        }
        // If the requested collection is close to the total combination count, enumerate remaining combinations.
        List<Trait> result = findUnusedCombination(layers, used, 0, new ArrayList<>());
        if (result != null) {
            used.add(combinationKey(result));
            return result;
        }
        throw new IOException("Could not find another unique combination.");
    }

    private List<Trait> findUnusedCombination(List<Layer> layers, Set<String> used,
                                               int index, List<Trait> current) {
        if (index == layers.size()) return used.contains(combinationKey(current)) ? null : new ArrayList<>(current);
        for (Trait trait : layers.get(index).traits) {
            current.add(trait);
            List<Trait> found = findUnusedCombination(layers, used, index + 1, current);
            current.remove(current.size() - 1);
            if (found != null) return found;
        }
        return null;
    }

    private Trait weightedChoice(List<Trait> traits, Random random) {
        long total = 0;
        for (Trait t : traits) total += t.weight;
        long pick = (long) (random.nextDouble() * total);
        for (Trait t : traits) {
            pick -= t.weight;
            if (pick < 0) return t;
        }
        return traits.get(traits.size() - 1);
    }

    private BufferedImage compose(List<Trait> chosen) {
        int width = chosen.get(0).image.getWidth();
        int height = chosen.get(0).image.getHeight();
        // Use the first layer as the canvas. Later layers are centered and alpha-composited over it.
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        g.setComposite(AlphaComposite.SrcOver);
        for (Trait trait : chosen) {
            int x = (width - trait.image.getWidth()) / 2;
            int y = (height - trait.image.getHeight()) / 2;
            g.drawImage(trait.image, x, y, null);
        }
        g.dispose();
        return canvas;
    }

    private void writeMetadata(Path path, String id, String imageName, List<Trait> chosen) throws IOException {
        StringBuilder json = new StringBuilder();
        json.append("{\n");
        json.append("  \"name\": \"Generated Collection #").append(id).append("\",\n");
        json.append("  \"description\": \"Generative artwork created with Java NFT Art Generator.\",\n");
        json.append("  \"image\": \"").append(jsonEscape(imageName)).append("\",\n");
        json.append("  \"edition\": ").append(Integer.parseInt(id)).append(",\n");
        json.append("  \"attributes\": [\n");
        for (int i = 0; i < chosen.size(); i++) {
            Trait t = chosen.get(i);
            json.append("    {\"trait_type\": \"").append(jsonEscape(t.layer))
                    .append("\", \"value\": \"").append(jsonEscape(t.name)).append("\"}");
            json.append(i == chosen.size() - 1 ? "\n" : ",\n");
        }
        json.append("  ]\n}\n");
        Files.writeString(path, json.toString(), StandardCharsets.UTF_8);
    }

    private String combinationKey(List<Trait> chosen) {
        StringJoiner joiner = new StringJoiner("|");
        for (Trait t : chosen) joiner.add(t.layer + ":" + t.name);
        return joiner.toString();
    }

    private String traitSummary(List<Trait> chosen) {
        StringJoiner joiner = new StringJoiner(", ");
        for (Trait t : chosen) joiner.add(t.layer + "=" + t.name);
        return joiner.toString();
    }

    private static int parseWeight(String filename) {
        // Example: Golden_Crown__weight-2.png gives this trait weight 2.
        String lower = filename.toLowerCase(Locale.ROOT);
        int marker = lower.lastIndexOf("__weight-");
        if (marker < 0) return 1;
        int start = marker + "__weight-".length();
        int end = lower.lastIndexOf('.');
        try { return Math.max(1, Integer.parseInt(lower.substring(start, end))); }
        catch (Exception e) { return 1; }
    }

    private static String removeExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        String name = dot > 0 ? filename.substring(0, dot) : filename;
        return name.replaceFirst("(?i)__weight-\\d+$", "").replace('_', ' ');
    }

    private static String jsonEscape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    private static class Layer {
        final String name; final List<Trait> traits;
        Layer(String name, List<Trait> traits) { this.name = name; this.traits = traits; }
    }
    private static class Trait {
        final String layer, name; final int weight; final BufferedImage image;
        Trait(String layer, String name, int weight, BufferedImage image) {
            this.layer = layer; this.name = name; this.weight = weight; this.image = image;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Main().setVisible(true));
    }
}
