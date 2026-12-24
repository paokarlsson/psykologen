package se.olaslab.psykologen.platform.json;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/** Tecken ur text, UTF-8-byte eller en ström, med gräns för storleken. */
abstract sealed class Input {
    static final int EOF = -1;

    abstract int read();

    abstract long offset();

    abstract boolean countsBytes();

    static Input of(String text, long maxSize) {
        return new Chars(new StringSource(text), maxSize);
    }

    static Input of(byte[] buffer, long maxSize) {
        return new Utf8(buffer, null, maxSize);
    }

    static Input of(InputStream stream, long maxSize) {
        return new Utf8(new byte[8192], stream, maxSize);
    }

    static Failure tooLarge(long max, long offset, String unit) {
        return new Failure("input larger than maxInputSize (" + max + " " + unit + ")", offset);
    }

    private sealed interface CharSource {
        int next();
    }

    private static final class Chars extends Input {
        private final CharSource source;
        private final long maxSize;
        private long count;
        private boolean ended;

        Chars(CharSource source, long maxSize) {
            this.source = source;
            this.maxSize = maxSize;
        }

        @Override
        int read() {
            if (ended) {
                return -1;
            }

            if (count == maxSize) {
                if (source.next() == -1) {
                    ended = true;
                    return -1;
                }

                throw tooLarge(maxSize, count, "chars");
            }

            int n = source.next();
            if (n == -1) {
                ended = true;
                return -1;
            }

            count++;
            return n;
        }

        @Override
        long offset() {
            return ended ? count : count - 1L;
        }

        @Override
        boolean countsBytes() {
            return false;
        }
    }

    static final class Failure extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final long offset;

        Failure(String message, long offset) {
            super(message, null, false, false);
            this.offset = offset;
        }
    }

    private static final class StringSource implements CharSource {
        private final String text;
        private int index;

        StringSource(String text) {
            this.text = text;
        }

        @Override
        public int next() {
            return index < text.length() ? text.charAt(index++) : -1;
        }
    }

    private static final class Utf8 extends Input {
        private final byte[] buffer;
        private final InputStream stream;
        private final long maxSize;
        private long consumed;
        private int position;
        private int end;
        private long offset;
        private int pendingLow = -1;
        private boolean ended;

        Utf8(byte[] buffer, InputStream stream, long maxSize) {
            this.buffer = buffer;
            this.stream = stream;
            this.maxSize = maxSize;
            end = stream == null ? buffer.length : 0;
        }

        @Override
        int read() {
            if (this.pendingLow >= 0) {
                int pendingLow = this.pendingLow;
                this.pendingLow = -1;
                return pendingLow;
            }

            offset = consumed;
            int nextByte = nextByte();
            if (nextByte < 0) {
                return -1;
            }

            if (nextByte < 128) {
                return nextByte;
            }

            int n;
            if (nextByte >= 194 && nextByte <= 223) {
                n = (nextByte & 31) << 6 | continuation(nextByte, 128, 191);
            } else if (nextByte >= 224 && nextByte <= 239) {
                int n2 = nextByte == 224 ? 160 : 128;
                int n3 = nextByte == 237 ? 159 : 191;
                n =
                        (nextByte & 15) << 12
                                | continuation(nextByte, n2, n3) << 6
                                | continuation(nextByte, 128, 191);
            } else {
                if (nextByte < 240 || nextByte > 244) {
                    throw new Failure(invalidStart(nextByte), offset);
                }

                int n4 = nextByte == 240 ? 144 : 128;
                int n5 = nextByte == 244 ? 143 : 191;
                n =
                        (nextByte & 7) << 18
                                | continuation(nextByte, n4, n5) << 12
                                | continuation(nextByte, 128, 191) << 6
                                | continuation(nextByte, 128, 191);
            }

            if (n >= 65536) {
                this.pendingLow = Character.lowSurrogate(n);
                return Character.highSurrogate(n);
            }

            return n;
        }

        private static String invalidStart(int b) {
            String reason =
                    b < 192
                            ? "a continuation byte cannot start a character"
                            : (b < 194
                                    ? "overlong encoding of an ASCII character"
                                    : "would encode a code point above U+10FFFF");
            return String.format("invalid UTF-8: byte 0x%02X (%s; RFC 3629 section 4)", b, reason);
        }

        private int continuation(int b, int min, int max) {
            long consumed = this.consumed;
            int nextByte = nextByte();
            if (nextByte < 0) {
                throw new Failure(
                        "invalid UTF-8: the input ends inside a character (RFC 3629 section 4)",
                        offset);
            }

            if (nextByte >= min && nextByte <= max) {
                return nextByte & 63;
            }

            String what;
            if (nextByte < 128 || nextByte > 191) {
                what = "not a continuation byte";
            } else if (b == 237) {
                what = "would encode a surrogate code point";
            } else if (b == 244) {
                what = "would encode a code point above U+10FFFF";
            } else {
                what = "overlong encoding";
            }

            throw new Failure(
                    String.format(
                            "invalid UTF-8: byte 0x%02X after 0x%02X (%s; RFC 3629 section 4)",
                            nextByte, b, what),
                    consumed);
        }

        private int nextByte() {
            if (ended) {
                return -1;
            }

            if (position == end && !fill()) {
                ended = true;
                return -1;
            }

            if (consumed == maxSize) {
                throw tooLarge(maxSize, consumed, "bytes");
            }

            consumed++;
            return buffer[position++] & 0xFF;
        }

        private boolean fill() {
            if (stream == null) {
                return false;
            }

            long remaining = maxSize - consumed;
            int toRead = remaining < buffer.length ? (int) remaining + 1 : buffer.length;

            try {
                int end = stream.read(buffer, 0, toRead);

                while (end == 0) {
                    end = stream.read(buffer, 0, toRead);
                }

                if (end < 0) {
                    return false;
                }

                position = 0;
                this.end = end;
                return true;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        long offset() {
            return offset;
        }

        @Override
        boolean countsBytes() {
            return true;
        }
    }
}
