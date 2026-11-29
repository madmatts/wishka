package pl.wishka.common.http;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

/**
 * Decides whether an IP address may be contacted by server-side fetches (CLAUDE.md §6, SSRF protection).
 *
 * <p>Only globally routable unicast addresses are allowed. Rejected: loopback, private (RFC 1918), CGNAT, link-local
 * (including the cloud metadata address 169.254.169.254), "this network", multicast, broadcast, reserved and
 * documentation ranges, IPv6 unique-local and link-local, and IPv6 forms that embed an IPv4 address (IPv4-mapped,
 * IPv4-compatible, NAT64, 6to4, Teredo) when the embedded address is not public.
 */
public final class AddressPolicy {

    private AddressPolicy() {}

    public static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }
        byte[] b = address.getAddress();
        return address instanceof Inet4Address ? isPublicV4(b) : isPublicV6(b);
    }

    private static boolean isPublicV4(byte[] b) {
        int first = b[0] & 0xff;
        int second = b[1] & 0xff;
        int third = b[2] & 0xff;
        if (first == 0 || first == 10 || first == 127) {
            return false; // "this network", private, loopback
        }
        if (first == 100 && (second & 0xc0) == 64) {
            return false; // 100.64.0.0/10 carrier-grade NAT
        }
        if (first == 169 && second == 254) {
            return false; // link-local incl. cloud metadata
        }
        if (first == 172 && (second & 0xf0) == 16) {
            return false; // 172.16.0.0/12
        }
        if (first == 192 && second == 168) {
            return false; // 192.168.0.0/16
        }
        if (first == 192 && second == 0 && (third == 0 || third == 2)) {
            return false; // IETF protocol assignments, TEST-NET-1
        }
        if (first == 198 && ((second & 0xfe) == 18 || (second == 51 && third == 100))) {
            return false; // benchmarking 198.18.0.0/15, TEST-NET-2
        }
        if (first == 203 && second == 0 && third == 113) {
            return false; // TEST-NET-3
        }
        return first < 224; // multicast, reserved 240/4 and broadcast
    }

    private static boolean isPublicV6(byte[] b) {
        int first = b[0] & 0xff;
        int second = b[1] & 0xff;
        if ((first & 0xfe) == 0xfc) {
            return false; // fc00::/7 unique local
        }
        if (first == 0xfe && (second & 0x80) == 0x80) {
            return false; // fe80::/10 link-local, fec0::/10 old site-local
        }
        if (first == 0x20 && second == 0x01 && b[2] == 0x0d && (b[3] & 0xff) == 0xb8) {
            return false; // 2001:db8::/32 documentation
        }
        if (first == 0x20 && second == 0x01 && b[2] == 0 && b[3] == 0) {
            return false; // 2001::/32 Teredo: tunnels to an address we cannot check
        }
        if (allZero(b, 0, 10) && (isFf(b, 10) || allZero(b, 10, 12))) {
            return isPublicEmbeddedV4(b, 12); // ::ffff:a.b.c.d mapped, ::a.b.c.d compatible
        }
        if (first == 0x00 && second == 0x64 && (b[2] & 0xff) == 0xff && (b[3] & 0xff) == 0x9b) {
            return isPublicEmbeddedV4(b, 12); // 64:ff9b::/96 NAT64
        }
        if (first == 0x20 && second == 0x02) {
            return isPublicEmbeddedV4(b, 2); // 2002::/16 6to4
        }
        return true;
    }

    private static boolean isPublicEmbeddedV4(byte[] b, int offset) {
        try {
            return isPublic(InetAddress.getByAddress(Arrays.copyOfRange(b, offset, offset + 4)));
        } catch (UnknownHostException impossible) {
            return false;
        }
    }

    private static boolean allZero(byte[] b, int from, int to) {
        for (int i = from; i < to; i++) {
            if (b[i] != 0) {
                return false;
            }
        }
        return true;
    }

    private static boolean isFf(byte[] b, int offset) {
        return (b[offset] & 0xff) == 0xff && (b[offset + 1] & 0xff) == 0xff;
    }
}
