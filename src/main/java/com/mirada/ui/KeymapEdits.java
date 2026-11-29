package com.mirada.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

/**
 * What Settings' list of commands and their keys decides (KBD-12, Pauta 6.2.0), without the toolkit:
 * which commands it lists and in what order, what its filter keeps, which command a key is already
 * taken by, and the user's layer of keys after each edit. {@link KeymapEditor} shows it.
 *
 * <p>The layer is {@link Keybindings#userLayer}: the user's {@code keys.<id>} with the palette's keys
 * under {@code palette.show}. An edit writes a command's keys whole, as {@code keys.<id>} always
 * replaces a command's keys; a command whose keys come out the keymap's own is dropped from the
 * layer, so it follows the keymap again.
 *
 * <p>A key another command has, where both work ({@link Command#context}), is a conflict: as in
 * Editora, the new binding wins once the user says so, and the key is taken from the other command,
 * which keeps the rest of its keys. Recording a key the command has already changes nothing.
 */
final class KeymapEdits {

    /** A key, as a canonical {@link KeyChord} token, that {@code command} holds. */
    record Conflict(Command command, String token) {}

    private KeymapEdits() {}

    /** Every command, by {@link Command#group} in the order the groups first come, then as declared. */
    static List<Command> commands() {
        Map<String, List<Command>> groups = new LinkedHashMap<>();
        for (Command command : Command.values())
            groups.computeIfAbsent(command.group(), g -> new ArrayList<>()).add(command);
        List<Command> out = new ArrayList<>();
        groups.values().forEach(out::addAll);
        return List.copyOf(out);
    }

    /**
     * Whether a row is kept for {@code query}: every word of it is in the command's title, its group,
     * its id or its keys ({@code keys}: as shown, and as tokens, so "ctrl+r" and "C-r" both find
     * Ctrl+R). A blank query keeps every row. Pure.
     */
    static boolean matches(String query, String title, String group, String id, String keys) {
        String text = (title + ' ' + group + ' ' + id + ' ' + keys).toLowerCase(Locale.ROOT);
        for (String word : query.toLowerCase(Locale.ROOT).strip().split("\\s+")) {
            if (!word.isEmpty() && !text.contains(word)) return false;
        }
        return true;
    }

    /** The other command {@code token} runs where {@code command}'s keys work, or null: free, or its own. */
    static @Nullable Command conflict(Keybindings keys, Command command, String token) {
        Command other = keys.commandFor(command.context(), token);
        return other == command ? null : other;
    }

    /**
     * The layer once {@code token} is one of {@code command}'s keys, after those it has: taken from
     * the command that has it ({@link #conflict}), which keeps its others. Pure.
     */
    static Map<String, String> withKey(Map<String, String> layer, Keybindings keys, Command command, String token) {
        String key = Keybindings.canonical(token);
        if (key == null) return layer;
        Map<String, String> out = new TreeMap<>(layer);
        List<String> mine = new ArrayList<>(keys.tokens(command));
        if (!mine.contains(key)) mine.add(key);
        out.put(command.id(), String.join(" ", mine));
        Command other = conflict(keys, command, key);
        if (other != null) out.put(other.id(), String.join(" ", without(keys.tokens(other), List.of(key))));
        return out;
    }

    /** The layer with {@code command} keyless: a blank binding, which unbinds. Pure. */
    static Map<String, String> withoutKeys(Map<String, String> layer, Command command) {
        Map<String, String> out = new TreeMap<>(layer);
        out.put(command.id(), "");
        return out;
    }

    /**
     * The layer with {@code command} back on the keymap's keys: its own binding gone, or for the
     * palette, whose keys are always the user's, {@code paletteDefaults}. Pure.
     */
    static Map<String, String> reset(Map<String, String> layer, Command command, String paletteDefaults) {
        Map<String, String> out = new TreeMap<>(layer);
        if (command == Command.PALETTE) out.put(command.id(), paletteDefaults);
        else out.remove(command.id());
        return out;
    }

    /**
     * The keys {@code reset} would give {@code command} back that another command holds then (the
     * user gave them away), each with that command: what a reset takes from them, asked about first.
     */
    static List<Conflict> taken(Keymap base, Map<String, String> reset, Command command, String paletteDefaults) {
        Keybindings after = Keybindings.layered(base, false, reset);
        List<String> defaults = command == Command.PALETTE
                ? Keybindings.words(paletteDefaults)
                : base.bindings().getOrDefault(command.id(), List.of());
        List<Conflict> out = new ArrayList<>();
        for (String token : defaults) {
            String key = Keybindings.canonical(token);
            if (key == null) continue;
            Command other = conflict(after, command, key);
            if (other != null && !out.contains(new Conflict(other, key))) out.add(new Conflict(other, key));
        }
        return List.copyOf(out);
    }

    /** {@code layer} with each conflict's key taken from its command, which keeps the rest of its keys. Pure. */
    static Map<String, String> taking(Map<String, String> layer, Keybindings keys, List<Conflict> taken) {
        Map<String, List<String>> lost = new LinkedHashMap<>();
        for (Conflict conflict : taken)
            lost.computeIfAbsent(conflict.command().id(), id -> new ArrayList<>())
                    .add(conflict.token());
        Map<String, String> out = new TreeMap<>(layer);
        lost.forEach((id, tokens) -> {
            Command command = Objects.requireNonNull(Command.byId(id));
            out.put(id, String.join(" ", without(keys.tokens(command), tokens)));
        });
        return out;
    }

    /**
     * {@code layer} without the commands whose keys are {@code base}'s own, the same keys in the same
     * order: they follow the keymap again. The palette's stay, as its keys are always the user's. Pure.
     */
    static Map<String, String> pruned(Keymap base, Map<String, String> layer) {
        Map<String, String> out = new TreeMap<>();
        layer.forEach((id, keys) -> {
            List<String> theirs = base.bindings().get(id);
            if (id.equals(Command.PALETTE.id())
                    || theirs == null
                    || !canonical(theirs).equals(canonical(Keybindings.words(keys)))) out.put(id, keys);
        });
        return out;
    }

    /** Whether {@code command}'s keys are the user's own in {@code layer}, not the keymap's. */
    static boolean changed(Map<String, String> layer, Command command, String paletteDefaults) {
        String keys = layer.get(command.id());
        if (command == Command.PALETTE) return keys != null && !keys.equals(paletteDefaults);
        return keys != null;
    }

    /** Whether {@code layer} leaves the palette without a key, which no edit may: it opens everything else. */
    static boolean paletteKeyless(Map<String, String> layer) {
        return Keybindings.words(layer.get(Command.PALETTE.id())).isEmpty();
    }

    /** {@code layer} without the palette's keys: the {@code keys.*} the settings write. Pure. */
    static Map<String, String> userKeys(Map<String, String> layer) {
        Map<String, String> out = new TreeMap<>(layer);
        out.remove(Command.PALETTE.id());
        return out;
    }

    private static List<String> canonical(List<String> tokens) {
        List<String> out = new ArrayList<>();
        for (String token : tokens) {
            String key = Keybindings.canonical(token);
            if (key != null) out.add(key);
        }
        return out;
    }

    private static List<String> without(List<String> tokens, List<String> gone) {
        List<String> out = new ArrayList<>(tokens);
        out.removeAll(gone);
        return out;
    }
}
