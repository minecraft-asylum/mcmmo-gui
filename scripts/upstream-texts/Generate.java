// Regenerates src/main/resources/upstream/: the texts of our open pull requests on mcMMO, which the menus show while
// mcMMO still shows its stock text for a key (UpstreamTexts.kt). See README.md next to this file.
//
//   java scripts/upstream-texts/Generate.java <mcMMO clone> [--remote origin]
//
// The clone needs the pull requests' branches under <remote>/ (minoneer/mcMMO) and their base commit. It is only
// read. java.util.Properties reads the files, as mcMMO's ResourceBundle does.

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Generate {

    /** mcMMO's master the three pull requests branch off (2026-11-26, the 2.3.x line); their facts were checked against it. */
    static final String BASE = "d3fc50d60";

    static final String LOCALES = "src/main/resources/locale/";

    /** [branch] holds every pull request of the language; [contains] are branches it is built on, checked to be in it. */
    record Language(String name, String branch, List<String> contains, String pullRequests) {}

    static final List<Language> LANGUAGES = List.of(
        new Language("en_US", "guide-fixes", List.of(), "mcMMO-Dev/mcMMO#5358 (guide-fixes)"),
        new Language("de", "german-guides", List.of("german-translation"),
            "mcMMO-Dev/mcMMO#5357 (german-translation) and #5359 (german-guides, on top of it)"));

    enum Kind { GUIDE, DESCRIPTION, NAME }

    /**
     * The keys the menus show (McmmoSource): guide sections, ability descriptions and the XP-gain line, skill and ability
     * names. Everything else a pull request changes (chat, headers, stat lines mcMMO writes itself) is left out. The
     * frame's words (Words, the refusals) are short labels mcMMO has in both languages, so the rule for names would never
     * fill them.
     */
    static Kind kind(String key) {
        if (key.matches("Guides\\.[A-Z][a-z]+\\.Section\\.\\d+")) return Kind.GUIDE;
        if (key.matches("[A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+\\.Description") || key.matches("Commands\\.XPGain\\.[A-Z][a-z]+")) return Kind.DESCRIPTION;
        if (key.matches("[A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+\\.Name") || key.matches("Overhaul\\.Name\\.[A-Z][a-z]+")) return Kind.NAME;
        return null;
    }

    record Entry(String key, Kind kind, String stock, boolean englishStock, String ours) {}

    static Path clone;
    static String remote = "origin";

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: java Generate.java <mcMMO clone> [--remote origin]");
            System.exit(2);
        }
        clone = Path.of(args[0]);
        for (int i = 1; i < args.length; i++) {
            if (args[i].equals("--remote")) remote = args[++i];
            else throw new IllegalArgumentException(args[i]);
        }
        Path out = findRoot().resolve("src/main/resources/upstream");
        Files.createDirectories(out);

        String base = git("rev-parse", "--short=9", BASE + "^{commit}").trim();
        String baseDate = git("show", "-s", "--format=%cs", base).trim();
        Properties baseEnglish = read(base, "en_US");

        for (Language language : LANGUAGES) {
            String branch = remote + "/" + language.branch();
            String head = git("rev-parse", "--short=9", branch + "^{commit}").trim();
            requireAncestor(base, branch);
            for (String inner : language.contains()) requireAncestor(remote + "/" + inner, branch);

            Properties before = read(base, language.name());
            Properties after = read(head, language.name());
            boolean english = language.name().equals("en_US");

            List<Entry> entries = new ArrayList<>();
            List<String> keptNames = new ArrayList<>();
            List<String> removed = new ArrayList<>();
            TreeSet<String> keys = new TreeSet<>(NATURAL);
            keys.addAll(before.stringPropertyNames());
            keys.addAll(after.stringPropertyNames());
            for (String key : keys) {
                Kind kind = kind(key);
                if (kind == null || Objects.equals(before.getProperty(key), after.getProperty(key))) continue;
                String ours = after.getProperty(key);
                if (ours == null) {
                    removed.add(key);
                    continue;
                }
                String own = before.getProperty(key);
                // What mcMMO shows for the key: its own, else (LocaleLoader) its English, else nothing
                String stock = own != null ? own : english ? null : baseEnglish.getProperty(key);
                // Names only where mcMMO has none in this language: chat keeps using mcMMO's, and so does the menu
                if (kind == Kind.NAME && own != null) {
                    keptNames.add(key);
                    continue;
                }
                entries.add(new Entry(key, kind, stock, own == null && stock != null, ours));
            }

            Path file = out.resolve("locale_" + language.name() + ".properties");
            String text = render(language, branch, head, base, baseDate, entries);
            Files.writeString(file, text, StandardCharsets.UTF_8);
            verify(file, entries);

            System.out.printf("%s: %d entries (%s), from %s %s%n", language.name(), entries.size(), counts(entries), branch, head);
            if (!keptNames.isEmpty()) System.out.printf("  names mcMMO has, left as they are: %s%n", keptNames);
            if (!removed.isEmpty()) System.out.printf("  removed by the pull request, left as mcMMO has them: %s%n", removed);
        }
    }

    static String counts(List<Entry> entries) {
        Map<Kind, Integer> counts = new LinkedHashMap<>();
        for (Kind kind : Kind.values()) counts.put(kind, 0);
        for (Entry entry : entries) counts.merge(entry.kind(), 1, Integer::sum);
        StringBuilder text = new StringBuilder();
        counts.forEach((kind, n) -> text.append(text.isEmpty() ? "" : ", ").append(n).append(' ').append(kind.name().toLowerCase()));
        return text.toString();
    }

    static String render(Language language, String branch, String head, String base, String baseDate, List<Entry> entries) {
        StringBuilder out = new StringBuilder();
        out.append("# Generated by scripts/upstream-texts/Generate.java from ").append(language.pullRequests()).append(":\n");
        out.append("# ").append(branch).append(' ').append(head).append(" against mcMMO's master ").append(base)
            .append(" (").append(baseDate).append("). Don't edit; change the pull request and run the script again.\n");
        out.append("#\n");
        out.append("# stock.<key>: what mcMMO shows for the key, which the pull request changes. No stock line: mcMMO has no text for it.\n");
        out.append("# ours.<key>: the pull request's text. The menus show it where mcMMO still shows its stock text (UpstreamTexts).\n");
        out.append("# Delete this file once mcMMO ships the pull requests: their texts then differ from stock and ours is no longer shown.\n");
        for (Entry entry : entries) {
            out.append('\n');
            if (entry.englishStock()) out.append("# mcMMO has no text in this language: its stock is mcMMO's English\n");
            if (entry.stock() != null) out.append("stock.").append(entry.key()).append('=').append(escape(entry.stock())).append('\n');
            out.append("ours.").append(entry.key()).append('=').append(escape(entry.ours())).append('\n');
        }
        return out.toString();
    }

    /** As Properties.load reads it back: UTF-8 as it is, the rest escaped. */
    static String escape(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\f' -> out.append("\\f");
                case ' ' -> out.append(i == 0 ? "\\ " : " ");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    static void verify(Path file, List<Entry> entries) throws IOException {
        Properties written = new Properties();
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            written.load(reader);
        }
        int expected = 0;
        for (Entry entry : entries) {
            check(Objects.equals(written.getProperty("stock." + entry.key()), entry.stock()), file, entry.key());
            check(Objects.equals(written.getProperty("ours." + entry.key()), entry.ours()), file, entry.key());
            expected += entry.stock() == null ? 1 : 2;
        }
        check(written.size() == expected, file, "size");
    }

    static void check(boolean ok, Path file, String what) {
        if (!ok) throw new IllegalStateException(file + " doesn't read back as written: " + what);
    }

    static Properties read(String revision, String language) throws IOException, InterruptedException {
        byte[] bytes = gitBytes("show", revision + ":" + LOCALES + "locale_" + language + ".properties");
        Properties properties = new Properties();
        properties.load(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8));
        return properties;
    }

    static void requireAncestor(String ancestor, String of) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("git", "-C", clone.toString(), "merge-base", "--is-ancestor", ancestor, of).inheritIO().start();
        if (process.waitFor() != 0) throw new IllegalStateException(ancestor + " is not in " + of + ": rebase the pull request, or update BASE");
    }

    static String git(String... args) throws IOException, InterruptedException {
        return new String(gitBytes(args), StandardCharsets.UTF_8);
    }

    static byte[] gitBytes(String... args) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("git", "-C", clone.toString()));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        byte[] out = process.getInputStream().readAllBytes();
        if (process.waitFor() != 0) throw new IllegalStateException("failed: " + String.join(" ", command));
        return out;
    }

    /** The repository this script is in: the first directory up from the working directory with settings.gradle.kts. */
    static Path findRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle.kts"))) return dir;
        }
        throw new IllegalStateException("run it inside the mcmmo-gui repository");
    }

    static final Pattern DIGITS = Pattern.compile("\\d+");

    /** Guides.X.Section.10 after .9. */
    static final Comparator<String> NATURAL = (a, b) -> {
        Matcher ma = DIGITS.matcher(a), mb = DIGITS.matcher(b);
        int ia = 0, ib = 0;
        while (ma.find(ia) && mb.find(ib)) {
            int c = a.substring(ia, ma.start()).compareTo(b.substring(ib, mb.start()));
            if (c != 0) return c;
            c = Long.compare(Long.parseLong(ma.group()), Long.parseLong(mb.group()));
            if (c != 0) return c;
            ia = ma.end();
            ib = mb.end();
        }
        return a.substring(ia).compareTo(b.substring(ib));
    };

}
