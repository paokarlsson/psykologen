package se.olaslab.psykologen.platform.web;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Avkodar vägen i anropet och avvisar vägar som kan tolkas på flera sätt. */
final class Decoding {

    private Decoding() {}

    static String decode(String text, boolean plusIsSpace) {
        boolean plain = true;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c <= ' ' || c >= 127) {
                return null;
            }

            if (c == '%' || c == '+' && plusIsSpace) {
                plain = false;
            }
        }

        if (plain) {
            return text;
        }

        byte[] decoded = new byte[text.length()];
        int length = 0;

        for (int j = 0; j < text.length(); j++) {
            char c = text.charAt(j);
            if (c == '%') {
                if (j + 2 >= text.length()) {
                    return null;
                }

                int high = Character.digit(text.charAt(j + 1), 16);
                int low = Character.digit(text.charAt(j + 2), 16);
                if (high < 0 || low < 0 || text.charAt(j + 1) > 127 || text.charAt(j + 2) > 127) {
                    return null;
                }

                decoded[length++] = (byte) (high << 4 | low);
                j += 2;
            } else if (c == '+' && plusIsSpace) {
                decoded[length++] = 32;
            } else {
                decoded[length++] = (byte) c;
            }
        }

        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(decoded, 0, length))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    static PathCheck checkPath(String path) {
        if (path.isEmpty() || path.charAt(0) != '/') {
            return new InvalidPath("the path does not start with /");
        }

        if (path.length() == 1) {
            return new ValidPath("/");
        }

        String[] parts = path.substring(1).split("/", -1);
        List<String> segments = new ArrayList<>(parts.length);

        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) {
                if (i < parts.length - 1) {
                    return new InvalidPath("the path has an empty segment (//)");
                }

                segments.add("");
            } else {
                String segment = decode(part, false);
                if (segment == null) {
                    return new InvalidPath("the path is not valid percent-encoded UTF-8");
                }

                for (int j = 0; j < segment.length(); j++) {
                    char c = segment.charAt(j);
                    if (c == '/') {
                        return new InvalidPath("the path has an encoded slash (%2F)");
                    }

                    if (c == '\\') {
                        return new InvalidPath("the path has an encoded backslash (%5C)");
                    }

                    if (c < ' ' || c == 127) {
                        return new InvalidPath("the path has an encoded control character");
                    }
                }

                if (segment.equals(".") || segment.equals("..")) {
                    return new InvalidPath("the path has a . or .. segment");
                }

                segments.add(segment);
            }
        }

        return new ValidPath("/" + String.join("/", segments));
    }

    record InvalidPath(String reason) implements PathCheck {}

    sealed interface PathCheck {}

    record ValidPath(String decoded) implements PathCheck {}
}
