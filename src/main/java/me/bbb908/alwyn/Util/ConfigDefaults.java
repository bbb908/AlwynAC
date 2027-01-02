package me.bbb908.alwyn.Util;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Adds options that exist in the bundled default config but are missing from
 * the user's config file, keeping their default values and comments.
 */
public final class ConfigDefaults {

    private ConfigDefaults() {
    }

    public static boolean apply(JavaPlugin plugin, String resourceName, File target) {
        InputStream resource = plugin.getResource(resourceName);
        if (resource == null) {
            return false;
        }
        return apply(resource, resourceName, target, plugin.getLogger());
    }

    static boolean apply(InputStream resource, String resourceName, File target, Logger logger) {
        String defaultText;
        try (InputStream in = resource) {
            defaultText = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            logger.warning("[Alwyn] Could not read default " + resourceName + ": " + e.getMessage());
            return false;
        }

        File parent = target.getParentFile();
        if (parent != null) {
            try {
                Files.createDirectories(parent.toPath());
            } catch (IOException e) {
                logger.warning("[Alwyn] Could not create the plugin data folder: " + e.getMessage());
                return false;
            }
        }

        if (!target.exists()) {
            try {
                Files.writeString(target.toPath(), defaultText, StandardCharsets.UTF_8);
                return true;
            } catch (IOException e) {
                logger.warning("[Alwyn] Could not write " + resourceName + ": " + e.getMessage());
                return false;
            }
        }

        String existingText;
        try {
            existingText = Files.readString(target.toPath(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            logger.warning("[Alwyn] Could not read " + resourceName + ": " + e.getMessage());
            return false;
        }

        YamlConfiguration defaults = YamlConfiguration.loadConfiguration(new StringReader(defaultText));
        YamlConfiguration existing = YamlConfiguration.loadConfiguration(new StringReader(existingText));

        List<String> missing = new ArrayList<>();
        collectMissing(defaults, existing, "", missing);
        if (missing.isEmpty()) {
            return false;
        }

        String lineEnding = existingText.contains("\r\n") ? "\r\n" : "\n";
        ParsedDefaults parsedDefaults = parse(defaultText);
        List<String> lines = splitLines(existingText);

        for (String path : missing) {
            KeyLine defaultKey = parsedDefaults.keys().get(path);
            if (defaultKey == null) {
                continue;
            }

            List<String> block = blockFor(parsedDefaults, defaultKey);
            String parentPath = parentPath(path);
            if (parentPath.isEmpty()) {
                if (!lines.isEmpty() && !lines.get(lines.size() - 1).isBlank()) {
                    lines.add("");
                }
                lines.addAll(block);
                continue;
            }

            ParsedDefaults live = parse(String.join("\n", lines));
            KeyLine liveParent = live.keys().get(parentPath);
            if (liveParent == null) {
                continue;
            }

            int insertAt = sectionEnd(lines, liveParent);
            KeyLine defaultParent = parsedDefaults.keys().get(parentPath);
            int indentDelta = defaultParent == null ? 0 : liveParent.indent() - defaultParent.indent();
            lines.addAll(insertAt, adjustIndent(block, indentDelta));
        }

        String updated = String.join(lineEnding, lines);
        if (!updated.endsWith(lineEnding) && !updated.isEmpty()) {
            updated += lineEnding;
        }

        try {
            Files.writeString(target.toPath(), updated, StandardCharsets.UTF_8);
            logger.info("[Alwyn] Added missing default option(s) to " + resourceName + ": "
                    + String.join(", ", missing));
            return true;
        } catch (IOException e) {
            logger.warning("[Alwyn] Could not save " + resourceName + ": " + e.getMessage());
            return false;
        }
    }

    private static void collectMissing(ConfigurationSection defaults,
                                       ConfigurationSection existing,
                                       String parentPath,
                                       List<String> missing) {
        for (String key : defaults.getKeys(false)) {
            String path = parentPath.isEmpty() ? key : parentPath + "." + key;
            if (!existing.isSet(key)) {
                missing.add(path);
                continue;
            }
            if (defaults.isConfigurationSection(key) && existing.isConfigurationSection(key)) {
                collectMissing(defaults.getConfigurationSection(key),
                        existing.getConfigurationSection(key), path, missing);
            }
        }
    }

    private static List<String> splitLines(String text) {
        String normalized = text.replace("\r\n", "\n");
        List<String> lines = new ArrayList<>();
        int start = 0;
        int end;
        while ((end = normalized.indexOf('\n', start)) >= 0) {
            lines.add(normalized.substring(start, end));
            start = end + 1;
        }
        if (start < normalized.length()) {
            lines.add(normalized.substring(start));
        }
        return lines;
    }

    private static ParsedDefaults parse(String text) {
        List<String> lines = splitLines(text);
        Map<String, KeyLine> keys = new LinkedHashMap<>();
        List<KeyLine> stack = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i);
            String trimmed = raw.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("-")) {
                continue;
            }

            int colon = trimmed.indexOf(':');
            if (colon <= 0) {
                continue;
            }

            int indent = leadingSpaces(raw);
            String key = unquote(trimmed.substring(0, colon).trim());
            String rest = trimmed.substring(colon + 1).trim();

            while (!stack.isEmpty() && stack.get(stack.size() - 1).indent() >= indent) {
                stack.remove(stack.size() - 1);
            }

            String parent = stack.isEmpty() ? "" : stack.get(stack.size() - 1).path();
            String path = parent.isEmpty() ? key : parent + "." + key;
            KeyLine line = new KeyLine(i, indent, path);
            keys.put(path, line);

            if (rest.isEmpty() || rest.startsWith("#")) {
                stack.add(line);
            }
        }

        return new ParsedDefaults(lines, keys);
    }

    private static List<String> blockFor(ParsedDefaults parsed, KeyLine keyLine) {
        List<String> lines = parsed.lines();
        int start = keyLine.lineIndex();
        while (start > 0 && lines.get(start - 1).trim().startsWith("#")) {
            start--;
        }

        int end = keyLine.lineIndex() + 1;
        for (int i = keyLine.lineIndex() + 1; i < lines.size(); i++) {
            String raw = lines.get(i);
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int indent = leadingSpaces(raw);
            if (indent > keyLine.indent()) {
                end = i + 1;
                continue;
            }
            break;
        }

        return new ArrayList<>(lines.subList(start, end));
    }

    private static int sectionEnd(List<String> lines, KeyLine parent) {
        int boundary = lines.size();
        for (int i = parent.lineIndex() + 1; i < lines.size(); i++) {
            String raw = lines.get(i);
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int indent = leadingSpaces(raw);
            if (trimmed.startsWith("#")) {
                if (indent <= parent.indent()) {
                    boundary = i;
                    break;
                }
                continue;
            }
            if (indent <= parent.indent()) {
                boundary = i;
                break;
            }
        }

        while (boundary > parent.lineIndex() + 1 && lines.get(boundary - 1).isBlank()) {
            boundary--;
        }
        return boundary;
    }

    private static List<String> adjustIndent(List<String> block, int delta) {
        if (delta == 0) {
            return block;
        }

        List<String> adjusted = new ArrayList<>(block.size());
        for (String line : block) {
            if (line.isBlank()) {
                adjusted.add(line);
                continue;
            }
            if (delta > 0) {
                adjusted.add(" ".repeat(delta) + line);
            } else {
                int remove = Math.min(-delta, leadingSpaces(line));
                adjusted.add(line.substring(remove));
            }
        }
        return adjusted;
    }

    private static int leadingSpaces(String line) {
        int count = 0;
        while (count < line.length() && line.charAt(count) == ' ') {
            count++;
        }
        return count;
    }

    private static String unquote(String key) {
        if (key.length() >= 2) {
            char first = key.charAt(0);
            char last = key.charAt(key.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return key.substring(1, key.length() - 1);
            }
        }
        return key;
    }

    private static String parentPath(String path) {
        int dot = path.lastIndexOf('.');
        return dot < 0 ? "" : path.substring(0, dot);
    }

    private record KeyLine(int lineIndex, int indent, String path) {
    }

    private record ParsedDefaults(List<String> lines, Map<String, KeyLine> keys) {
    }
}
