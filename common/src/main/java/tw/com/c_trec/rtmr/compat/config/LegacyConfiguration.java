package tw.com.c_trec.rtmr.compat.config;

import jp.ngt.rtm.RTMCore;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * The subset of Forge's {@code net.minecraftforge.common.config.Configuration} that RTM uses, reading and writing the
 * same text format, so a 1.7.10 / 1.12.2 server's {@code config/rtm.cfg} keeps working:
 * <pre>
 * # Configuration file
 *
 * sound {
 *     # comment
 *     I:"sound train"=100
 * }
 * </pre>
 * Categories are lower-cased (Forge's default for custom categories) and sorted, properties sorted by name; types
 * I / B / D / S. Unknown lines and list properties ({@code S:name <} ... {@code >}) are kept as read.
 */
public final class LegacyConfiguration {
    private final File file;
    private final Map<String, Category> categories = new TreeMap<>();
    /** the file could not be read: {@link #save} leaves it as it is (writing the defaults would lose the player's settings) */
    private boolean readFailed;

    public LegacyConfiguration(File file) {
        this.file = file;
    }

    public File getConfigFile() {
        return this.file;
    }

    public void load() {
        this.categories.clear();
        this.readFailed = false;
        if (!this.file.exists()) {
            return;
        }
        try (BufferedReader reader = Files.newBufferedReader(this.file.toPath(), StandardCharsets.UTF_8)) {
            Category current = null;
            String line;
            List<String> listValues = null;
            Property listProp = null;
            while ((line = reader.readLine()) != null) {
                String s = line.trim();
                if (listValues != null) {
                    if (s.equals(">")) {
                        listProp.value = String.join("\n", listValues);
                        listValues = null;
                        listProp = null;
                    } else {
                        listValues.add(s);
                    }
                    continue;
                }
                if (s.isEmpty() || s.startsWith("#")) {
                    continue;
                }
                if (s.endsWith("{")) {
                    String name = unquote(s.substring(0, s.length() - 1).trim());
                    current = this.getCategory(name);
                } else if (s.equals("}")) {
                    current = null;
                } else if (current != null && s.length() > 2 && s.charAt(1) == ':') {
                    char type = s.charAt(0);
                    String rest = s.substring(2);
                    if (rest.endsWith("<")) {
                        Property p = new Property(unquote(rest.substring(0, rest.length() - 1).trim()), "", type);
                        p.isList = true;
                        current.properties.put(p.name, p);
                        listValues = new ArrayList<>();
                        listProp = p;
                        continue;
                    }
                    int eq = indexOfAssign(rest);
                    if (eq < 0) {
                        continue;
                    }
                    Property p = new Property(unquote(rest.substring(0, eq).trim()), rest.substring(eq + 1), type);
                    current.properties.put(p.name, p);
                }
            }
        } catch (IOException e) {
            this.categories.clear();
            this.readFailed = true;
            RTMCore.LOGGER.error("[config] could not read {}: this game runs with the default settings and leaves the file "
                    + "as it is; fix the file (or delete it to get one with the defaults) and start again", this.file, e);
        }
    }

    /** writes the file whole or not at all; not when it could not be read */
    public void save() {
        if (this.readFailed) {
            RTMCore.LOGGER.error("[config] {} not written: it could not be read when the game started", this.file);
            return;
        }
        Path target = this.file.toPath();
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            File parent = this.file.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                w.write("# Configuration file\n\n");
                for (Category c : this.categories.values()) {
                    w.write(quoteIfNeeded(c.name) + " {\n");
                    boolean first = true;
                    for (Property p : c.properties.values()) {
                        if (!first) {
                            w.write("\n");
                        }
                        first = false;
                        if (p.comment != null && !p.comment.isEmpty()) {
                            for (String cl : p.comment.split("\n")) {
                                w.write("    # " + cl + "\n");
                            }
                        }
                        if (p.isList) {
                            w.write("    " + p.type + ":" + quoteIfNeeded(p.name) + " <\n");
                            if (!p.value.isEmpty()) {
                                for (String v : p.value.split("\n")) {
                                    w.write("        " + v + "\n");
                                }
                            }
                            w.write("     >\n");
                        } else {
                            w.write("    " + p.type + ":" + quoteIfNeeded(p.name) + "=" + p.value + "\n");
                        }
                    }
                    w.write("}\n\n\n");
                }
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            RTMCore.LOGGER.error("[config] could not write {}", this.file, e);
        }
    }

    public Category getCategory(String name) {
        String key = name.toLowerCase(Locale.ENGLISH);
        return this.categories.computeIfAbsent(key, Category::new);
    }

    public Collection<Category> getCategories() {
        return this.categories.values();
    }

    public Property get(String category, String key, int defaultValue) {
        return this.get(category, key, Integer.toString(defaultValue), 'I');
    }

    public Property get(String category, String key, boolean defaultValue) {
        return this.get(category, key, Boolean.toString(defaultValue), 'B');
    }

    public Property get(String category, String key, double defaultValue) {
        return this.get(category, key, Double.toString(defaultValue), 'D');
    }

    public Property get(String category, String key, String defaultValue) {
        return this.get(category, key, defaultValue, 'S');
    }

    private Property get(String category, String key, String defaultValue, char type) {
        Category c = this.getCategory(category);
        Property p = c.properties.get(key);
        if (p == null || p.isList) {
            p = new Property(key, defaultValue, type);
            c.properties.put(key, p);
        } else if (p.type != type || !p.isValid(type)) {
            // Forge: a property read with another type is replaced by the default
            p.type = type;
            if (!p.isValid(type)) {
                p.value = defaultValue;
            }
        }
        p.defaultValue = defaultValue;
        return p;
    }

    private static int indexOfAssign(String s) {
        if (s.startsWith("\"")) {
            int end = s.indexOf('"', 1);
            return end < 0 ? -1 : s.indexOf('=', end);
        }
        return s.indexOf('=');
    }

    private static String unquote(String s) {
        return s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"") ? s.substring(1, s.length() - 1) : s;
    }

    private static String quoteIfNeeded(String name) {
        for (int i = 0; i < name.length(); ++i) {
            char c = name.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '.' || c == '_' || c == '-')) {
                return "\"" + name + "\"";
            }
        }
        return name;
    }

    public static final class Category {
        public final String name;
        private final Map<String, Property> properties = new TreeMap<>();

        Category(String name) {
            this.name = name;
        }

        public Collection<Property> getProperties() {
            return this.properties.values();
        }

        /** Forge ConfigCategory#remove (fixRTM MainConfig migrates a removed key with it) */
        public Property remove(String key) {
            return this.properties.remove(key);
        }

        public Property get(String key) {
            return this.properties.get(key);
        }
    }

    public static final class Property {
        public final String name;
        private String value;
        private String defaultValue;
        private char type;
        private boolean isList;
        private String comment;
        /** Forge 1.12 Property#setRequiresMcRestart: the value is only read at start-up (marked in the config screen) */
        private boolean requiresMcRestart;

        Property(String name, String value, char type) {
            this.name = name;
            this.value = value;
            this.defaultValue = value;
            this.type = type;
        }

        boolean isValid(char t) {
            try {
                switch (t) {
                    case 'I':
                        Integer.parseInt(this.value);
                        return true;
                    case 'D':
                        Double.parseDouble(this.value);
                        return true;
                    case 'B':
                        return "true".equalsIgnoreCase(this.value) || "false".equalsIgnoreCase(this.value);
                    default:
                        return true;
                }
            } catch (NumberFormatException e) {
                return false;
            }
        }

        public char getType() {
            return this.type;
        }

        public String getString() {
            return this.value;
        }

        public String getDefault() {
            return this.defaultValue;
        }

        public int getInt() {
            try {
                return Integer.parseInt(this.value);
            } catch (NumberFormatException e) {
                return Integer.parseInt(this.defaultValue);
            }
        }

        public double getDouble() {
            try {
                return Double.parseDouble(this.value);
            } catch (NumberFormatException e) {
                return Double.parseDouble(this.defaultValue);
            }
        }

        public boolean getBoolean() {
            return Boolean.parseBoolean(this.value);
        }

        public void set(String value) {
            this.value = value;
        }

        public Property setRequiresMcRestart(boolean requiresMcRestart) {
            this.requiresMcRestart = requiresMcRestart;
            return this;
        }

        public boolean requiresMcRestart() {
            return this.requiresMcRestart;
        }

        public String getComment() {
            return this.comment;
        }

        public void setComment(String comment) {
            this.comment = comment;
        }

        /** Forge Property#setValidValues; the config screen cycles through them */
        private String[] validValues;

        public Property setValidValues(String[] values) {
            this.validValues = values;
            return this;
        }

        public String[] getValidValues() {
            return this.validValues;
        }
    }
}
