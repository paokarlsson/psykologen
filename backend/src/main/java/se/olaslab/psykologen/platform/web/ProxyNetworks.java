package se.olaslab.psykologen.platform.web;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Betrodda proxyer som en lista med nätverk. */
final class ProxyNetworks implements TrustedProxies {
    static final ProxyNetworks PRIVATE =
            of(
                    "10.0.0.0/8",
                    "172.16.0.0/12",
                    "192.168.0.0/16",
                    "127.0.0.0/8",
                    "::1/128",
                    "fc00::/7");
    private final List<Network> networks;

    private ProxyNetworks(List<Network> networks) {
        this.networks = networks;
    }

    static ProxyNetworks of(String... networks) {
        Objects.requireNonNull(networks, "networks");
        String[] entries = networks.clone();

        for (String entry : entries) {
            Objects.requireNonNull(entry, "a network is null");
        }

        if (entries.length == 0) {
            throw new IllegalArgumentException(
                    "TrustedProxies.of needs at least one network, such as \"172.18.0.5\" or"
                            + " \"10.0.0.0/8\"");
        }

        List<String> problems = new ArrayList<>();
        List<Network> parsed = new ArrayList<>(entries.length);

        for (String entry : entries) {
            Network network = parse(entry, problems);
            if (network != null) {
                parsed.add(network);
            }
        }

        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join("\n", problems));
        }

        return new ProxyNetworks(List.copyOf(parsed));
    }

    private static Network parse(String entry, List<String> problems) {
        String quoted = "\"" + Text.escape(entry, 100) + "\"";
        int slash = entry.indexOf('/');
        String literal = slash < 0 ? entry : entry.substring(0, slash);
        InetAddress address = IpLiteral.address(literal);
        if (address == null) {
            problems.add(
                    "trusted proxy "
                            + quoted
                            + " is not an IP address with an optional /prefix (an IP literal such"
                            + " as 10.0.0.0/8 or fc00::/7; no host name, brackets, zone, port or"
                            + " spaces)");
            return null;
        }

        if (literal.indexOf(':') >= 0 && address instanceof Inet4Address) {
            problems.add(
                    "trusted proxy "
                            + quoted
                            + " is an IPv4-mapped IPv6 address; write an IPv4 network as IPv4, such"
                            + " as 10.0.0.0/8");
            return null;
        }

        byte[] bits = address.getAddress();
        int bitCount = bits.length * 8;
        int prefix = slash < 0 ? bitCount : prefixLength(entry.substring(slash + 1), bitCount);
        if (prefix < 0) {
            problems.add(
                    "trusted proxy "
                            + quoted
                            + " has an invalid prefix length: decimal 0 to "
                            + bitCount
                            + " without a sign or a leading zero");
            return null;
        }

        byte[] masked = bits.clone();

        for (int i = prefix; i < bitCount; i++) {
            masked[i / 8] = (byte) (masked[i / 8] & ~(128 >>> i % 8));
        }

        if (Arrays.equals(masked, bits)) {
            return new Network(bits, prefix, entry);
        }

        problems.add(
                "trusted proxy "
                        + quoted
                        + " has bits set after the first "
                        + prefix
                        + " bits; did you mean \""
                        + IpLiteral.format(masked)
                        + "/"
                        + prefix
                        + "\"?");
        return null;
    }

    private static int prefixLength(String text, int max) {
        if (text.isEmpty() || text.length() > 3 || text.length() > 1 && text.charAt(0) == '0') {
            return -1;
        }

        int length = 0;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }

            length = length * 10 + (c - '0');
        }

        return length <= max ? length : -1;
    }

    @Override
    public boolean trusts(InetAddress address) {
        Objects.requireNonNull(address, "address");
        byte[] bytes = address.getAddress();

        for (Network network : networks) {
            if (network.contains(bytes)) {
                return true;
            }
        }

        return false;
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder("TrustedProxies[");

        for (int i = 0; i < networks.size(); i++) {
            out.append(i == 0 ? "" : ", ").append(networks.get(i).entry);
        }

        return out.append(']').toString();
    }

    private static final class Network {
        private final byte[] bytes;
        private final int prefix;
        private final String entry;

        Network(byte[] bytes, int prefix, String entry) {
            this.bytes = bytes;
            this.prefix = prefix;
            this.entry = entry;
        }

        boolean contains(byte[] bytes) {
            if (bytes.length != this.bytes.length) {
                return false;
            }

            int wholeBytes = prefix / 8;

            for (int i = 0; i < wholeBytes; i++) {
                if (bytes[i] != this.bytes[i]) {
                    return false;
                }
            }

            int extraBits = prefix % 8;
            if (extraBits == 0) {
                return true;
            }

            int mask = 255 << 8 - extraBits & 0xFF;
            return (bytes[wholeBytes] & mask) == (this.bytes[wholeBytes] & mask);
        }
    }
}
