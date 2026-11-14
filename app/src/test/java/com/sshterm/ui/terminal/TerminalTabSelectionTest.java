package com.sshterm.ui.terminal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Standalone regression checks; no Android runtime or live SSH connection needed. */
public final class TerminalTabSelectionTest {
    public static void main(String[] args) {
        check(Arrays.asList("A", "B", "C"), "A", "A", "B");
        check(Arrays.asList("A", "B", "C"), "B", "B", "C");
        check(Arrays.asList("A", "B", "C"), "C", "C", "B");
        check(Arrays.asList("A", "B", "C"), "B", "A", "B");
        check(Arrays.asList("A", "B", "C"), "B", "C", "B");
        check(Collections.singletonList("A"), "A", "A", null);
        check(Arrays.asList("A", "B"), "B", "missing", "B");
        check(Arrays.asList("A", "B"), "missing", "A", "B");
        check(Collections.emptyList(), "A", "A", null);

        int combinations = 0;
        for (int size = 1; size <= 8; size++) {
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < size; i++) ids.add("session-" + i);
            for (int active = 0; active < size; active++) {
                for (int closed = 0; closed < size; closed++) {
                    List<String> remaining = new ArrayList<>(ids);
                    remaining.remove(closed);
                    String expected = remaining.isEmpty() ? null
                            : active != closed ? ids.get(active)
                            : remaining.get(Math.min(closed, remaining.size() - 1));
                    check(ids, ids.get(active), ids.get(closed), expected);
                    combinations++;
                }
            }
        }
        System.out.println("PASS: 9 regression cases + " + combinations + " tab-close combinations");
    }

    private static void check(List<String> ids, String active, String closed, String expected) {
        String actual = TerminalTabSelectionKt.activeSessionIdAfterClose(ids, active, closed);
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("ids=" + ids + ", active=" + active + ", closed=" + closed
                    + ": expected " + expected + ", got " + actual);
        }
    }
}
