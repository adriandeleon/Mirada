package com.mirada.ui;

import java.util.List;

import javafx.scene.Node;

import org.jspecify.annotations.Nullable;

/**
 * The window's regions, the image and the panels open beside it, and which one Next Region and
 * Previous Region move the focus to (ACC-06, Pauta 6.2.0). Editora's {@code otherWindow}.
 */
final class Regions {

    private Regions() {}

    /**
     * The region after ({@code step} 1) or before (-1) {@code current} of {@code size}, wrapping. With
     * the focus in none of them (the window itself, as it starts) it is taken to be on the first, the
     * image, which is where the keys act. Pure.
     */
    static int next(int current, int step, int size) {
        if (size <= 0) return -1;
        return Math.floorMod(Math.max(current, 0) + step, size);
    }

    /** Which of {@code regions} holds {@code focused} (or is it), or -1 for none. */
    static int indexOfContaining(List<? extends Node> regions, @Nullable Node focused) {
        for (Node at = focused; at != null; at = at.getParent()) {
            int index = regions.indexOf(at);
            if (index >= 0) return index;
        }
        return -1;
    }
}
