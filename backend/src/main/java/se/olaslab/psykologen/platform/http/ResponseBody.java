package se.olaslab.psykologen.platform.http;

import java.util.Arrays;

/** Svarets kropp: tom eller byte i minnet. */
public sealed interface ResponseBody {
    ResponseBody EMPTY = new Empty();

    public record Bytes(byte[] bytes) implements ResponseBody {
        public Bytes {
            bytes = bytes.clone();
        }

        /** En kopia, så att svaret inte kan ändras efteråt. */
        @Override
        public byte[] bytes() {
            return bytes.clone();
        }

        int length() {
            return bytes.length;
        }

        byte[] unsafeArray() {
            return bytes;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Bytes bytes && Arrays.equals(bytes.bytes, this.bytes);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(bytes);
        }

        @Override
        public String toString() {
            return "Bytes[" + bytes.length + " bytes]";
        }
    }

    public record Empty() implements ResponseBody {}
}
