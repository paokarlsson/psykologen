package se.olaslab.psykologen.platform.http;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Objects;

/** Håller reda på när en skrivning började, så att servern kan avbryta en som fastnat. */
final class GuardedOutput extends OutputStream {
    static final int SLICE = 16384;
    private final OutputStream out;
    private volatile long writingSince;

    GuardedOutput(OutputStream out) {
        this.out = out;
    }

    @Override
    public void write(int b) throws IOException {
        write(new byte[] {(byte) b}, 0, 1);
    }

    @Override
    public void write(byte[] bytes, int offset, int length) throws IOException {
        Objects.checkFromIndexSize(offset, length, bytes.length);

        while (length > 0) {
            int slice = Math.min(SLICE, length);
            writingSince = System.nanoTime() | 1L;

            try {
                out.write(bytes, offset, slice);
            } finally {
                writingSince = 0L;
            }

            offset += slice;
            length -= slice;
        }
    }

    @Override
    public void flush() throws IOException {
        out.flush();
    }

    boolean stalled(long now, long limitNanos) {
        long since = this.writingSince;
        return since != 0L && now - since > limitNanos;
    }
}
