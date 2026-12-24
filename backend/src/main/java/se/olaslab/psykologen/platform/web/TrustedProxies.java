package se.olaslab.psykologen.platform.web;

import java.net.InetAddress;

/** Vilka avsändare vars {@code X-Forwarded-*} går att lita på. */
@FunctionalInterface
public interface TrustedProxies {
    boolean trusts(InetAddress address);

    static TrustedProxies privateNetworks() {
        return ProxyNetworks.PRIVATE;
    }

    static TrustedProxies of(String... networks) {
        return ProxyNetworks.of(networks);
    }
}
