package se.olaslab.psykologen.platform.json.codec;

/** Vägen till värdet som läses eller skrivs just nu. */
final class Path {
    static final Path ROOT = new Path(null, null, -1, false);
    private final Path parent;
    private final String name;
    private final int index;
    private final boolean cut;
    private final int depth;

    private Path(Path parent, String name, int index, boolean cut) {
        this.parent = parent;
        this.name = name;
        this.index = index;
        this.cut = cut;
        depth = parent == null ? 0 : parent.depth + 1;
    }

    Path member(String name) {
        return new Path(this, name, -1, false);
    }

    Path key(String name) {
        return new Path(this, name, -1, name.length() > 40);
    }

    Path element(int index) {
        return new Path(this, null, index, false);
    }

    @Override
    public String toString() {
        Path[] paths = new Path[depth];
        Path parent = this;

        for (int i = depth - 1; i >= 0; i--) {
            paths[i] = parent;
            parent = parent.parent;
        }

        StringBuilder out = new StringBuilder("$");

        for (Path path : paths) {
            if (path.name == null) {
                out.append('[').append(path.index).append(']');
            } else if (path.cut) {
                out.append('[').append(Messages.excerpt(path.name)).append(']');
            } else if (isIdentifier(path.name)) {
                out.append('.').append(path.name);
            } else {
                out.append("[\"");
                Messages.appendEscaped(out, path.name, path.name.length(), true);
                out.append("\"]");
            }
        }

        return out.toString();
    }

    private static boolean isIdentifier(String name) {
        if (name.isEmpty()) {
            return false;
        }

        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean allowed = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_' || c == '$';
            if (!allowed && (i <= 0 || c < '0' || c > '9')) {
                return false;
            }
        }

        return true;
    }
}
