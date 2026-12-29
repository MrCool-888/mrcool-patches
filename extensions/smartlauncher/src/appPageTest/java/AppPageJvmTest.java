package app.mrcool.extension.smartlauncher;

import java.util.List;

import static app.mrcool.extension.smartlauncher.AppPageBackground.Transition.opacity;
import static app.mrcool.extension.smartlauncher.Launcher034.field;

public final class AppPageJvmTest {
    record Metrics(int a, int b) {}
    record Grid(int a, int b, List<Object> d, List<Object> e) {}
    public record PageItem(Object b) {}
    record Model(String a, int c) {}
    public record Row(int j, Integer p, Model d) {
        public String c() { return "games"; }
        public String n() { return "Example"; }
    }

    private static void check(boolean pass) {
        if (!pass) throw new AssertionError();
    }

    public static void main(String[] args) throws Exception {
        check(opacity(false, false, 0.6f) == 0f);
        check(opacity(true, true, 0f) == 1f);
        check(opacity(false, true, 0.25f) == 0.5f);
        check(opacity(true, false, 0.75f) == 0.5f);
        check(opacity(true, false, 1f) == 0f);
        check(opacity(false, true, 1.1f) == 1f);

        Metrics metrics = new Metrics(2, 2);
        Object first = DrawerRepository.reserve(new Grid(3, 7, List.of(), List.of()), metrics, 1).get(0);
        Object elsewhere = DrawerRepository.reserve(new Grid(2, 7, List.of(), List.of()), metrics, 2).get(1);
        Grid page = new Grid(3, 7, List.of(elsewhere), List.of(new PageItem(field(first, "c"))));
        List<Object> slots = DrawerRepository.reserve(page, metrics, 3);
        check(slots.size() == 3);
        for (int i = 0; i < slots.size(); i++) {
            Object slot = slots.get(i);
            check((int) field(slot, "a") == 3 && (int) field(slot, "b") == 7);
            Object cell = field(slot, "c");
            check((float) field(cell, "x") == (i + 1) % 2 && (float) field(cell, "y") == (i + 1) / 2);
        }
        try {
            DrawerRepository.reserve(page, metrics, 4);
            throw new AssertionError("Should reject the entire batch");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("space"));
        }

        var app = new DrawerRepository.App(new Row(8, 4, new Model("game", -1)), false);
        var second = new DrawerRepository.App(new Row(9, null, new Model("game", -1)), false);
        check(app.parent == 4 && app.id != second.id);
        check(MultipleApps.uninstallPackages(List.of(app, second), "home").equals(List.of("game")));
        try {
            MultipleApps.uninstallPackages(List.of(app), "game");
            throw new AssertionError("Should exclude the launcher");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("Smart Launcher"));
        }
        System.out.println("PASS panel transitions, active page reservations, overflow and uninstall selection");
    }
}
