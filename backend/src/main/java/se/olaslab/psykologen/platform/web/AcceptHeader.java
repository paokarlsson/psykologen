package se.olaslab.psykologen.platform.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Huvudet {@code Accept}, och valet av den medietyp klienten helst vill ha. */
public final class AcceptHeader {
    public static final int MAX_RANGES = 100;
    public static final AcceptHeader ANY = new AcceptHeader(List.of());
    private final List<Range> ranges;

    private AcceptHeader(List<Range> ranges) {
        this.ranges = ranges;
    }

    public static AcceptHeader parse(List<String> values) {
        List<Range> ranges = new ArrayList<>();

        for (String value : values) {
            split(Objects.requireNonNull(value, "value"), ranges);
        }

        return ranges.isEmpty() ? ANY : new AcceptHeader(List.copyOf(ranges));
    }

    private static void split(String header, List<Range> ranges) {
        int start = 0;
        boolean quoted = false;

        for (int i = 0; i < header.length(); i++) {
            char c = header.charAt(i);
            if (quoted) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    quoted = false;
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                add(header.substring(start, i), ranges);
                start = i + 1;
            }
        }

        add(header.substring(start), ranges);
    }

    private static void add(String range, List<Range> ranges) {
        String stripped = stripWhitespace(range);
        if (!stripped.isEmpty()) {
            if (ranges.size() == MAX_RANGES) {
                throw new IllegalArgumentException("invalid Accept: more than 100 media ranges");
            }

            MediaTypeParser.Parsed parsed = MediaTypeParser.parse(stripped, true);
            ranges.add(new Range(parsed.mediaType(), parsed.quality()));
        }
    }

    private static String stripWhitespace(String text) {
        int start = 0;
        int end = text.length();

        while (start < end && (text.charAt(start) == ' ' || text.charAt(start) == '\t')) {
            start++;
        }

        while (end > start && (text.charAt(end - 1) == ' ' || text.charAt(end - 1) == '\t')) {
            end--;
        }

        return text.substring(start, end);
    }

    public int quality(MediaType offered) {
        checkOffered(offered);
        if (ranges.isEmpty()) {
            return 1000;
        }

        int bestSpecificity = -1;
        int quality = 0;

        for (Range range : ranges) {
            if (range.range().includes(offered)) {
                int specificity = range.specificity();
                if (specificity > bestSpecificity) {
                    bestSpecificity = specificity;
                    quality = range.quality();
                } else if (specificity == bestSpecificity) {
                    quality = Math.max(quality, range.quality());
                }
            }
        }

        return quality;
    }

    public Optional<MediaType> negotiate(List<MediaType> offered) {
        Objects.requireNonNull(offered, "offered");
        if (offered.isEmpty()) {
            throw new IllegalArgumentException("offer at least one media type");
        }

        MediaType best = null;
        int bestQuality = 0;

        for (MediaType candidate : offered) {
            int quality = quality(candidate);
            if (quality > bestQuality) {
                best = candidate;
                bestQuality = quality;
            }
        }

        return Optional.ofNullable(best);
    }

    private static void checkOffered(MediaType offered) {
        Objects.requireNonNull(offered, "offered");
        if (offered.isWildcard()) {
            throw new IllegalArgumentException(
                    "an offered media type must not be a wildcard: " + offered);
        }
    }

    @Override
    public String toString() {
        if (ranges.isEmpty()) {
            return "*/*";
        }

        StringBuilder out = new StringBuilder();

        for (Range range : ranges) {
            if (!out.isEmpty()) {
                out.append(", ");
            }

            out.append(range.range());
            if (range.quality() != 1000) {
                out.append(";q=")
                        .append(range.quality() / 1000)
                        .append('.')
                        .append(String.format("%03d", range.quality() % 1000));
            }
        }

        return out.toString();
    }

    public record Range(MediaType range, int quality) {
        public Range(MediaType range, int quality) {
            Objects.requireNonNull(range, "range");
            if (quality < 0 || quality > 1000) {
                throw new IllegalArgumentException(
                        "quality must be between 0 and 1000, was " + quality);
            }

            this.range = range;
            this.quality = quality;
        }

        int specificity() {
            int level = range.type().equals("*") ? 0 : (range.subtype().equals("*") ? 1 : 2);
            return level * 1000 + range.parameters().size();
        }
    }
}
