// The production host exposes these three grid classes in its default package.
public final class yb5 {
    private final boolean[][] used;

    public yb5(int columns, int rows) {
        used = new boolean[rows][columns];
    }

    public void e(zn1 cell, boolean value) {
        used[(int) cell.y][(int) cell.x] = value;
    }

    public boolean a(int width, int height, float[] xy) {
        if (width != 1 || height != 1) throw new AssertionError();
        for (int y = 0; y < used.length; y++) {
            for (int x = 0; x < used[y].length; x++) {
                if (used[y][x]) continue;
                xy[0] = x;
                xy[1] = y;
                return true;
            }
        }
        return false;
    }
}

final class zn1 {
    final float x, y;

    zn1(float x, float y, int width, int height) {
        if (width != 1 || height != 1) throw new AssertionError();
        this.x = x;
        this.y = y;
    }
}

final class z39 {
    final int a, b;
    final zn1 c;

    z39(int screen, int config, zn1 cell, int layer) {
        a = screen;
        b = config;
        c = cell;
    }
}
