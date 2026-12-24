package se.olaslab.psykologen.platform.web;

import java.net.InetAddress;
import java.util.Arrays;

/** IP-adresser i text, utan uppslagning i DNS. */
final class IpLiteral {
    private IpLiteral() {}

    static InetAddress address(String text) {
        byte[] parsed = parse(text);
        if (parsed == null) {
            return null;
        }

        InetAddress address;
        try {
            address = InetAddress.ofLiteral(text);
        } catch (IllegalArgumentException e) {
            return null;
        }

        return sameAddress(address.getAddress(), parsed) ? address : null;
    }

    static byte[] parse(String text) {
        return text.indexOf(':') >= 0 ? ipv6(text) : ipv4(text, 0, text.length());
    }

    static boolean isMapped(byte[] address) {
        if (address.length == 16 && address[10] == -1 && address[11] == -1) {
            for (int i = 0; i < 10; i++) {
                if (address[i] != 0) {
                    return false;
                }
            }

            return true;
        }

        return false;
    }

    private static boolean sameAddress(byte[] address, byte[] parsed) {
        return address.length == parsed.length
                ? Arrays.equals(address, parsed)
                : address.length == 4
                        && isMapped(parsed)
                        && Arrays.equals(address, 0, 4, parsed, 12, 16);
    }

    private static byte[] ipv4(String text, int start, int end) {
        byte[] bytes = new byte[4];
        int pos = start;

        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                if (pos >= end || text.charAt(pos) != '.') {
                    return null;
                }

                pos++;
            }

            int digitsStart = pos;

            int octet;
            for (octet = 0;
                    pos < end && pos - digitsStart < 3 && isDigit(text.charAt(pos));
                    pos++) {
                octet = octet * 10 + (text.charAt(pos) - '0');
            }

            int digits = pos - digitsStart;
            if (digits == 0 || octet > 255 || digits > 1 && text.charAt(digitsStart) == '0') {
                return null;
            }

            bytes[i] = (byte) octet;
        }

        return pos == end ? bytes : null;
    }

    private static byte[] ipv6(String text) {
        int length = text.length();
        int[] words = new int[8];
        int wordCount = 0;
        int gap = -1;
        int pos = 0;
        if (text.startsWith("::")) {
            gap = 0;
            pos = 2;
        }

        while (pos < length) {
            if (wordCount == 8) {
                return null;
            }

            int digitsStart = pos;

            int word;
            for (word = 0;
                    pos < length && pos - digitsStart < 4 && hex(text.charAt(pos)) >= 0;
                    pos++) {
                word = word * 16 + hex(text.charAt(pos));
            }

            if (pos < length && text.charAt(pos) == '.') {
                byte[] tail = wordCount <= 6 ? ipv4(text, digitsStart, length) : null;
                if (tail == null) {
                    return null;
                }

                words[wordCount++] = (tail[0] & 255) << 8 | tail[1] & 255;
                words[wordCount++] = (tail[2] & 255) << 8 | tail[3] & 255;
                break;
            }

            if (pos == digitsStart) {
                return null;
            }

            words[wordCount++] = word;
            if (pos == length) {
                break;
            }

            if (text.charAt(pos) != ':') {
                return null;
            }

            pos++;
            if (pos < length && text.charAt(pos) == ':') {
                if (gap >= 0) {
                    return null;
                }

                gap = wordCount;
                pos++;
            } else if (pos == length) {
                return null;
            }
        }

        if (!(gap < 0 ? wordCount == 8 : wordCount <= 7)) {
            return null;
        }

        byte[] result = new byte[16];

        for (int i = 0; i < wordCount; i++) {
            int target = gap >= 0 && i >= gap ? i + 8 - wordCount : i;
            result[2 * target] = (byte) (words[i] >> 8);
            result[2 * target + 1] = (byte) words[i];
        }

        return result;
    }

    static String format(byte[] address) {
        if (address.length == 4) {
            return (address[0] & 0xFF)
                    + "."
                    + (address[1] & 0xFF)
                    + "."
                    + (address[2] & 0xFF)
                    + "."
                    + (address[3] & 0xFF);
        }

        int[] words = new int[8];

        for (int i = 0; i < 8; i++) {
            words[i] = (address[2 * i] & 255) << 8 | address[2 * i + 1] & 255;
        }

        int zerosStart = -1;
        int zerosLength = 1;

        for (int j = 0; j < 8; j++) {
            int run = 0;

            while (j + run < 8 && words[j + run] == 0) {
                run++;
            }

            if (run > zerosLength) {
                zerosStart = j;
                zerosLength = run;
            }

            j += run;
        }

        StringBuilder out = new StringBuilder();

        for (int k = 0; k < 8; k++) {
            if (k == zerosStart) {
                out.append("::");
                k += zerosLength - 1;
            } else {
                if (!out.isEmpty() && out.charAt(out.length() - 1) != ':') {
                    out.append(':');
                }

                out.append(Integer.toHexString(words[k]));
            }
        }

        return out.toString();
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static int hex(char c) {
        if (c >= '0' && c <= '9') {
            return c - 48;
        }

        if (c >= 'a' && c <= 'f') {
            return c - 97 + 10;
        }

        return c >= 65 && c <= 70 ? c - 65 + 10 : -1;
    }
}
