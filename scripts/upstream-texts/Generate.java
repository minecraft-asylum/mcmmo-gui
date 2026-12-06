// Regenerates src/main/resources/upstream/: the texts of our open pull requests on mcMMO, which the menus show while
// mcMMO still shows its stock text for a key (UpstreamTexts.kt). See README.md next to this file.
//
//   java scripts/upstream-texts/Generate.java <mcMMO clone> [--remote origin] [--local]
//
// The clone needs the pull requests' branches under <remote>/ (minoneer/mcMMO) and their base commit. It is only
// read. java.util.Properties reads the files, as mcMMO's ResourceBundle does. The committed files come from <remote>,
// the pull requests as mcMMO sees them. --local reads the clone's own branches instead, to try commits not pushed yet:
// only where each holds all of <remote>/<branch>, and the files say so.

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
import java.util.Locale;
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

    /**
     * [branch] holds every pull request of the language; [contains] are branches it is built on, checked to be in it.
     * [base] is the mcMMO commit the branch is compared with: its texts are the stock ones, for German its English too.
     * Each language has its own, so that when mcMMO ships one language's pull request, the other's branch is rebased
     * onto that release and its base moves with it, while the first is deleted.
     */
    record Language(String name, String branch, List<String> contains, String base, String pullRequests) {}

    static final List<Language> LANGUAGES = List.of(
        new Language("en_US", "guide-fixes", List.of(), BASE, "mcMMO-Dev/mcMMO#5358 (guide-fixes)"),
        new Language("de", "german-guides", List.of("german-translation"), BASE,
            "mcMMO-Dev/mcMMO#5357 (german-translation) and #5359 (german-guides, on top of it)"));

    enum Kind { GUIDE, DESCRIPTION, NAME, STAT }

    /**
     * Where the pull request renames something mcMMO already has a name for in that language (Salvage's Bergung, which it
     * calls Verwertung), the menus keep mcMMO's name, and so do the texts we bundle: a page never shows one name in its
     * title and another in its text. Each place a bundled text of the pull request uses such a name is changed here, by
     * hand and reviewed with its sentence, since a name of another gender or one without an article changes the words
     * around it. [from] occurs exactly [times] in the pull request's text for [key] and is replaced there.
     *
     * The same way, [Reason.SHORTER_NAME] adjustments give a skill our own shorter name ([SHORTER_NAMES]) where the
     * pull request's doesn't fit a menu button; the pull request keeps its name, by our choice.
     *
     * The script stops when an adjustment no longer applies (the pull request changed that text: read it again and
     * adjust), when a bundled text still uses a renamed name (the renames are found from the name keys, not listed
     * here) or a name of [SHORTER_NAMES] in any case or inflection, and when an adjustment's key isn't bundled. A text
     * that is mcMMO's own once adjusted is left out. A stat line of a renamed ability is bundled only with an
     * adjustment. The pull requests themselves keep their names; once mcMMO ships them, its texts differ from stock and
     * take over, its long names included.
     */
    record Adjustment(String language, String key, String from, String to, int times, Reason reason) {
        Adjustment(String language, String key, String from, String to, int times) {
            this(language, key, from, to, times, Reason.MCMMO_NAME);
        }

        Adjustment(String language, String key, String from, String to) {
            this(language, key, from, to, 1);
        }

        /** Our shorter name for a German skill, where the pull request's is too long for the menus (SHORTER_NAMES). */
        static Adjustment shorter(String key, String from, String to) {
            return new Adjustment("de", key, from, to, 1, Reason.SHORTER_NAME);
        }
    }

    enum Reason {
        /** mcMMO's name where the pull request renames something mcMMO already names. */
        MCMMO_NAME,
        /** Our shorter name, where the pull request's is too long for a skill button. */
        SHORTER_NAME
    }

    /**
     * Skill names of the pull request ([name]) that don't fit a skill button with its level, and what the menus call
     * the skill instead. Our choice, not the pull request's: mcMMO gets the long names. No bundled text of [language]
     * may contain [name] in any case or inflection (Armbrustschießens, armbrustschießen-); ADJUSTMENTS change each.
     */
    record ShorterName(String language, String name, String shorter) {}

    static final List<ShorterName> SHORTER_NAMES = List.of(
        new ShorterName("de", "Armbrustschießen", "Armbrust"),
        new ShorterName("de", "Streitkolbenkampf", "Streitkolben"));

    static final List<Adjustment> ADJUSTMENTS = List.of(
        // Fishing: Superangel (die), not Meisterangler (der); Fischers-Diät, as Hylian Glück without an article
        new Adjustment("de", "Guides.Fishing.Section.3", "Wie funktioniert Meisterangler?", "Wie funktioniert die Superangel?"),
        new Adjustment("de", "Guides.Fishing.Section.5", "Wie funktioniert die Fischermahlzeit?", "Wie funktioniert Fischers-Diät?"),
        // Mining: Superbrecher, as mcMMO writes the ability and its stat line
        new Adjustment("de", "Guides.Mining.Section.2", "Super-Brecher", "Superbrecher", 2),
        new Adjustment("de", "Guides.Mining.Section.3", "Super-Brecher", "Superbrecher", 2),
        // Salvage: the skill is Bergung (die, as Verwertung); the action stays verwerten, as in mcMMO's own texts
        new Adjustment("de", "Guides.Salvage.Section.0", "Verwertung", "Bergung", 2),
        new Adjustment("de", "Guides.Salvage.Section.4", "Magische Verwertung", "Magische Bergung"),
        new Adjustment("de", "Salvage.SubSkill.ScrapCollector.Description", "Eine perfekte Verwertung erfordert", "Perfektes Verwerten erfordert"),
        new Adjustment("de", "Salvage.SubSkill.UnderstandingTheArt.Description", "Aspekten der Verwertung.", "Aspekten der Bergung."),
        // Smelting: mcMMO calls its passive Die Kunst des Bergbaus (die Kunst, genitive as before)
        new Adjustment("de", "Guides.Smelting.Section.1", "Die Kunst des\n&eSchmelzens", "Die Kunst des\n&eBergbaus"),
        new Adjustment("de", "Guides.Smelting.Section.4", "Kunst des Schmelzens", "Kunst des Bergbaus", 2),
        // Swords: Rupture is Entzweiung (die, as Blutung); bluten as a verb stays
        new Adjustment("de", "Guides.Swords.Section.1", "und können Blutung bekommen.", "und können von Entzweiung getroffen werden."),
        new Adjustment("de", "Guides.Swords.Section.3", "Blutung", "Entzweiung", 4),
        new Adjustment("de", "Swords.SubSkill.SerratedStrikes.Description", "Chance auf Blutung!", "Chance auf Entzweiung!"),
        new Adjustment("de", "Swords.SubSkill.Rupture.Stat.TickDamage", "&3Blutung, Schaden je Tick:", "&3Entzweiung, Schaden je Tick:"),
        new Adjustment("de", "Swords.SubSkill.Rupture.Stat.ExplosionDamage", "&3Blutung, Explosionsschaden:", "&3Entzweiung, Explosionsschaden:"),
        // Our shorter skill names (SHORTER_NAMES): Armbrust (die), Streitkolben (der), the weapons' names. "Beim
        // Armbrust" wouldn't work, so the guide says "In diesem Skill"; the line break moves so the lines stay short
        Adjustment.shorter("Overhaul.Name.Crossbows", "Armbrustschießen", "Armbrust"),
        Adjustment.shorter("Guides.Crossbows.Section.0", "&3Über Armbrustschießen:\n&eBeim Armbrustschießen geht es ums Schießen mit\n&eder Armbrust.",
            "&3Über Armbrust:\n&eIn diesem Skill geht es ums Schießen mit der\n&eArmbrust."),
        Adjustment.shorter("Overhaul.Name.Maces", "Streitkolbenkampf", "Streitkolben"),
        Adjustment.shorter("Guides.Maces.Section.0", "&3Über Streitkolbenkampf:\n&eBeim Streitkolbenkampf geht es darum,",
            "&3Über Streitkolben:\n&eIn diesem Skill geht es darum,"));

    static String adjusted(Language language, String key, String ours) {
        for (Adjustment adjustment : ADJUSTMENTS) {
            if (!adjustment.language().equals(language.name()) || !adjustment.key().equals(key)) continue;
            int found = occurrences(ours, adjustment.from());
            if (found != adjustment.times()) {
                throw new IllegalStateException(language.name() + " " + key + ": \"" + adjustment.from() + "\" occurs " + found
                    + " times, not " + adjustment.times() + ". The pull request changed this text: review it and ADJUSTMENTS.");
            }
            ours = ours.replace(adjustment.from(), adjustment.to());
        }
        return ours;
    }

    static boolean isAdjusted(Language language, String key) {
        return !reasons(language, key).isEmpty();
    }

    /** Why the text of [key] was adjusted, in the order of Reason; empty if it wasn't. */
    static TreeSet<Reason> reasons(Language language, String key) {
        TreeSet<Reason> reasons = new TreeSet<>();
        for (Adjustment a : ADJUSTMENTS) {
            if (a.language().equals(language.name()) && a.key().equals(key)) reasons.add(a.reason());
        }
        return reasons;
    }

    /**
     * [name] anywhere in [text], in any case or inflection (as part of a word, hyphenated, also across a line break,
     * with ss for ß and a for ä, as in a plural with umlaut), read without colour codes and line breaks.
     */
    static boolean contains(String text, String name) {
        String plain = text.replaceAll("&[0-9a-fk-or]|\\[\\[[A-Z_]+]]", "").replaceAll("-[ \\t]*\\n\\s*", "").replaceAll("\\s+", " ");
        return folded(plain).contains(folded(name));
    }

    static String folded(String text) {
        return text.toLowerCase(Locale.ROOT).replace("ß", "ss").replace("ä", "a").replace("ö", "o").replace("ü", "u")
                .replace("-", "").replace("\u00AD", "");
    }

    static int occurrences(String text, String part) {
        int count = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) count++;
        return count;
    }

    /** [name] as a word of [text], read without colour codes and line breaks; a leading article is left out of the name. */
    static boolean names(String text, String name) {
        String plain = text.replaceAll("&[0-9a-fk-or]|\\[\\[[A-Z_]+]]", "").replaceAll("\\s+", " ");
        String word = name.replaceFirst("^(Die|Der|Das) ", "");
        return Pattern.compile("(?<!\\p{L})" + Pattern.quote(word) + "(?!\\p{L})").matcher(plain).find();
    }

    /** A stat line's placeholders: plain {n}, each once, which UpstreamTexts matches in mcMMO's line and fills in ours. */
    static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    /**
     * The keys the menus show (McmmoSource): guide sections, ability descriptions and the XP-gain line, skill and ability
     * names, and the labels and lines of a skill page's stats (mcMMO writes those lines itself; UpstreamTexts finds its
     * stock text in them). Everything else a pull request changes (chat, headers) is left out. The frame's words (Words,
     * the refusals) are short labels mcMMO has in both languages, so the rule for names would never fill them.
     */
    static Kind kind(String key) {
        if (key.matches("Guides\\.[A-Z][a-z]+\\.Section\\.\\d+")) return Kind.GUIDE;
        if (key.matches("[A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+\\.Description") || key.matches("Commands\\.XPGain\\.[A-Z][a-z]+")) return Kind.DESCRIPTION;
        if (key.matches("[A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+\\.Name") || key.matches("Overhaul\\.Name\\.[A-Z][a-z]+")) return Kind.NAME;
        if (key.matches("[A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+\\.Stat(\\.[A-Za-z0-9]+)?")) return Kind.STAT;
        return null;
    }

    static final Pattern SUB_SKILL = Pattern.compile("([A-Z][a-z]+\\.SubSkill\\.[A-Za-z]+)\\..+");

    /** A sub-skill's key root (Swords.SubSkill.Rupture), or null for another key. */
    static String subSkill(String key) {
        Matcher matcher = SUB_SKILL.matcher(key);
        return matcher.matches() ? matcher.group(1) : null;
    }

    /** Why UpstreamTexts couldn't swap [ours] in for [stock] in a stat line, or null. */
    static String statProblem(String stock, String ours) {
        if (stock == null) return "mcMMO has no text to find in its line";
        if (stock.contains("'") || ours.contains("'")) return "an apostrophe, which MessageFormat would drop";
        List<String> inStock = placeholders(stock), inOurs = placeholders(ours);
        if (inStock.size() != new TreeSet<>(inStock).size()) return "a placeholder twice";
        if (!new TreeSet<>(inStock).equals(new TreeSet<>(inOurs))) return "other placeholders than mcMMO's";
        String rest = PLACEHOLDER.matcher(stock + ours).replaceAll("");
        if (rest.contains("{") || rest.contains("}")) return "a placeholder other than {n}";
        return null;
    }

    static List<String> placeholders(String text) {
        List<String> found = new ArrayList<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) found.add(matcher.group(1));
        return found;
    }

    record Entry(String key, Kind kind, String stock, boolean englishStock, String ours, TreeSet<Reason> adjusted) {}

    static Path clone;
    static String remote = "origin";
    /** Read the clone's own branches (refs/heads) instead of <remote>'s. */
    static boolean local = false;

    /** The ref [branch] is read from: fully qualified, so a tag or another remote of that name is never taken. */
    static String ref(String branch) {
        return local ? "refs/heads/" + branch : "refs/remotes/" + remote + "/" + branch;
    }

    /**
     * With --local: [branch] must hold everything <remote>/[branch] has, so a stale local branch is never read; returns
     * how many of its commits <remote> doesn't have yet. Without: 0.
     */
    static int unpushed(String branch) throws IOException, InterruptedException {
        if (!local) return 0;
        String pushed = "refs/remotes/" + remote + "/" + branch;
        git("rev-parse", "--verify", "--quiet", pushed + "^{commit}");
        if (!isAncestor(pushed, ref(branch))) {
            throw new IllegalStateException(ref(branch) + " lacks commits of " + pushed + ": pull or rebase it first, or read " + remote);
        }
        return Integer.parseInt(git("rev-list", "--count", pushed + ".." + ref(branch)).trim());
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: java Generate.java <mcMMO clone> [--remote origin] [--local]");
            System.exit(2);
        }
        clone = Path.of(args[0]);
        for (int i = 1; i < args.length; i++) {
            if (args[i].equals("--remote")) remote = args[++i];
            else if (args[i].equals("--local")) local = true;
            else throw new IllegalArgumentException(args[i]);
        }
        Path out = findRoot().resolve("src/main/resources/upstream");
        Files.createDirectories(out);

        for (Language language : LANGUAGES) {
            String base = git("rev-parse", "--short=9", language.base() + "^{commit}").trim();
            String baseDate = git("show", "-s", "--format=%cs", base).trim();
            Properties baseEnglish = read(base, "en_US");
            String branch = ref(language.branch());
            String head = git("rev-parse", "--short=9", branch + "^{commit}").trim();
            requireAncestor(base, branch);
            int unpushed = unpushed(language.branch());
            for (String inner : language.contains()) {
                requireAncestor(ref(inner), branch);
                unpushed(inner);
            }

            Properties before = read(base, language.name());
            Properties after = read(head, language.name());
            boolean english = language.name().equals("en_US");

            List<Entry> entries = new ArrayList<>();
            List<String> keptNames = new ArrayList<>();
            List<String> skippedStats = new ArrayList<>();
            List<String> removed = new ArrayList<>();
            List<String> sameAsStock = new ArrayList<>();
            List<String> adjustedKeys = new ArrayList<>();
            TreeSet<String> keys = new TreeSet<>(NATURAL);
            keys.addAll(before.stringPropertyNames());
            keys.addAll(after.stringPropertyNames());
            // Names the pull request gives what mcMMO already has a name for (which the menus keep), and their sub-skills
            Map<String, String> renames = new LinkedHashMap<>();
            List<String> renamed = new ArrayList<>();
            for (String key : keys) {
                String name = before.getProperty(key);
                if (kind(key) == Kind.NAME && name != null && after.getProperty(key) != null && !name.equals(after.getProperty(key))) {
                    renames.put(after.getProperty(key), name);
                    if (subSkill(key) != null) renamed.add(subSkill(key));
                }
            }
            for (String key : keys) {
                Kind kind = kind(key);
                if (kind == null || Objects.equals(before.getProperty(key), after.getProperty(key))) continue;
                String ours = after.getProperty(key);
                if (ours == null) {
                    removed.add(key);
                    continue;
                }
                if (isAdjusted(language, key)) adjustedKeys.add(key);
                ours = adjusted(language, key, ours);
                String own = before.getProperty(key);
                // What mcMMO shows for the key: its own, else (LocaleLoader) its English, else nothing
                String stock = own != null ? own : english ? null : baseEnglish.getProperty(key);
                // Names and stat labels only where mcMMO has none in this language: chat keeps using mcMMO's, and so
                // does the menu. A stat line names its ability, so it follows the name.
                if ((kind == Kind.NAME || kind == Kind.STAT) && own != null) {
                    keptNames.add(key);
                    continue;
                }
                // A stat line of a renamed ability would call it by the pull request's name, unless adjusted to mcMMO's
                String problem = kind != Kind.STAT ? null
                    : renamed.contains(subSkill(key)) && !isAdjusted(language, key) ? "it names the ability as the pull request renames it, and ADJUSTMENTS has none for it"
                    : statProblem(stock, ours);
                if (problem != null) {
                    skippedStats.add(key + " (" + problem + ")");
                    continue;
                }
                if (ours.equals(stock)) {
                    sameAsStock.add(key);
                    continue;
                }
                entries.add(new Entry(key, kind, stock, own == null && stock != null, ours, reasons(language, key)));
            }
            List<String> unused = new ArrayList<>();
            for (Adjustment adjustment : ADJUSTMENTS) {
                if (adjustment.language().equals(language.name()) && !adjustedKeys.contains(adjustment.key())) unused.add(adjustment.key());
            }
            if (!unused.isEmpty()) throw new IllegalStateException(language.name() + ": ADJUSTMENTS for keys the pull request doesn't change: " + unused);
            List<String> unadjusted = new ArrayList<>();
            for (Entry entry : entries) {
                for (String name : renames.keySet()) {
                    if (names(entry.ours(), name)) unadjusted.add(entry.key() + " says " + name + " (mcMMO: " + renames.get(name) + ")");
                }
            }
            if (!unadjusted.isEmpty()) throw new IllegalStateException(language.name() + ": the pull request's names, not mcMMO's: " + unadjusted + ". Add them to ADJUSTMENTS.");
            List<String> unshortened = new ArrayList<>();
            for (Entry entry : entries) {
                for (ShorterName shorter : SHORTER_NAMES) {
                    if (shorter.language().equals(language.name()) && contains(entry.ours(), shorter.name())) {
                        unshortened.add(entry.key() + " says " + shorter.name() + " (ours: " + shorter.shorter() + ")");
                    }
                }
            }
            if (!unshortened.isEmpty()) throw new IllegalStateException(language.name() + ": the pull request's long names, not our shorter ones: " + unshortened + ". Add them to ADJUSTMENTS.");

            Path file = out.resolve("locale_" + language.name() + ".properties");
            String text = render(language, branch, head, unpushed, base, baseDate, entries);
            Files.writeString(file, text, StandardCharsets.UTF_8);
            verify(file, entries);

            System.out.printf("%s: %d entries (%s), from %s %s%s%n", language.name(), entries.size(), counts(entries), branch, head,
                unpushed > 0 ? " (" + unpushed + " commits not on " + remote + " yet)" : "");
            if (!renames.isEmpty()) System.out.printf("  renamed by the pull request, mcMMO's name kept: %s%n", renames);
            List<String> toMcmmo = adjustedKeys.stream().filter(k -> reasons(language, k).contains(Reason.MCMMO_NAME)).toList();
            List<String> toShorter = adjustedKeys.stream().filter(k -> reasons(language, k).contains(Reason.SHORTER_NAME)).toList();
            if (!toMcmmo.isEmpty()) System.out.printf("  adjusted to mcMMO's names: %s%n", toMcmmo);
            if (!toShorter.isEmpty()) System.out.printf("  adjusted to our shorter names: %s%n", toShorter);
            if (!sameAsStock.isEmpty()) System.out.printf("  mcMMO's own text once adjusted, left out: %s%n", sameAsStock);
            if (!keptNames.isEmpty()) System.out.printf("  names and stats mcMMO has, left as they are: %s%n", keptNames);
            if (!skippedStats.isEmpty()) System.out.printf("  stat lines left out: %s%n", skippedStats);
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

    static String render(Language language, String branch, String head, int unpushed, String base, String baseDate, List<Entry> entries) {
        StringBuilder out = new StringBuilder();
        out.append("# Generated by scripts/upstream-texts/Generate.java from ").append(language.pullRequests()).append(":\n");
        out.append("# ").append(branch).append(' ').append(head);
        if (unpushed > 0) out.append(" (").append(unpushed).append(" commits not pushed to ").append(remote).append(" when generated)");
        out.append(" against mcMMO's master ").append(base)
            .append(" (").append(baseDate).append("). Don't edit; change the pull request (or the script's ADJUSTMENTS) and run it again.\n");
        out.append("#\n");
        out.append("# stock.<key>: what mcMMO shows for the key, which the pull request changes. No stock line: mcMMO has no text for it.\n");
        out.append("# ours.<key>: the pull request's text. The menus show it where mcMMO still shows its stock text (UpstreamTexts).\n");
        out.append("# Delete this file once mcMMO ships these pull requests: their texts then differ from stock and ours is no longer shown.\n");
        if (!language.name().equals("en_US")) {
            out.append("# Where mcMMO has no text in this language, stock is its English: if mcMMO ships the English pull request first,\n");
            out.append("# rebase this one onto that release, set its base to it and run the script again (README).\n");
        }
        List<String> shorter = new ArrayList<>();
        for (ShorterName name : SHORTER_NAMES) {
            if (name.language().equals(language.name())) shorter.add(name.shorter() + " (" + name.name() + ")");
        }
        if (!shorter.isEmpty()) {
            out.append("# Our shorter skill names, which fit a skill button, differ from the pull request's by our choice: ")
                .append(String.join(", ", shorter)).append(".\n");
            out.append("# Once mcMMO ships the pull request, its texts take over, its long names included.\n");
        }
        for (Entry entry : entries) {
            out.append('\n');
            if (entry.englishStock()) out.append("# mcMMO has no text in this language: its stock is mcMMO's English\n");
            if (entry.adjusted().contains(Reason.MCMMO_NAME)) out.append("# The pull request's text with mcMMO's names (ADJUSTMENTS)\n");
            if (entry.adjusted().contains(Reason.SHORTER_NAME)) out.append("# The pull request's text with our shorter skill name (ADJUSTMENTS)\n");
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
        if (!isAncestor(ancestor, of)) throw new IllegalStateException(ancestor + " is not in " + of + ": rebase the pull request, or update BASE");
    }

    static boolean isAncestor(String ancestor, String of) throws IOException, InterruptedException {
        Process process = new ProcessBuilder("git", "-C", clone.toString(), "merge-base", "--is-ancestor", ancestor, of).inheritIO().start();
        int exit = process.waitFor();
        if (exit > 1) throw new IllegalStateException("git merge-base failed for " + ancestor + " and " + of);
        return exit == 0;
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
