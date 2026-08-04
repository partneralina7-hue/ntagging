package com.ntagging.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 解析安全策略使用的客户端地址。
 *
 * <p>默认完全忽略转发头。只有直连地址命中部署方明确配置的可信代理 CIDR 时，才会读取
 * {@code X-Forwarded-For}；地址解析只处理 IPv4/IPv6 字面量，不调用 DNS。</p>
 */
@Component
public class ClientAddressResolver {

    private final List<CidrRange> trustedProxyRanges;

    public ClientAddressResolver(@Value("${TRUSTED_PROXY_CIDRS:}") String configuredCidrs) {
        this.trustedProxyRanges = parseCidrs(configuredCidrs);
    }

    public String resolve(HttpServletRequest request) {
        String directAddress = request.getRemoteAddr() == null ? "" : request.getRemoteAddr().trim();
        if (trustedProxyRanges.isEmpty()) {
            return directAddress;
        }

        ParsedAddress direct = ParsedAddress.parse(directAddress);
        if (direct == null || !isTrusted(direct)) {
            return directAddress;
        }

        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor == null || forwardedFor.isBlank()) {
            return directAddress;
        }

        String[] values = forwardedFor.split(",", -1);
        List<ParsedAddress> chain = new ArrayList<>(values.length);
        for (String value : values) {
            ParsedAddress address = ParsedAddress.parse(value.trim());
            if (address == null) {
                // 任一节点无效时拒绝使用整条链，避免攻击者借部分合法前缀改变限流 key。
                return directAddress;
            }
            chain.add(address);
        }

        for (int index = chain.size() - 1; index >= 0; index--) {
            ParsedAddress candidate = chain.get(index);
            if (!isTrusted(candidate)) {
                return candidate.canonical();
            }
        }
        return directAddress;
    }

    private boolean isTrusted(ParsedAddress address) {
        return trustedProxyRanges.stream().anyMatch(range -> range.contains(address));
    }

    private List<CidrRange> parseCidrs(String configuredCidrs) {
        if (configuredCidrs == null || configuredCidrs.isBlank()) {
            return List.of();
        }
        List<CidrRange> ranges = new ArrayList<>();
        for (String value : configuredCidrs.split(",", -1)) {
            String cidr = value.trim();
            if (cidr.isEmpty()) {
                throw new IllegalArgumentException("TRUSTED_PROXY_CIDRS contains an empty CIDR.");
            }
            ranges.add(CidrRange.parse(cidr));
        }
        return Collections.unmodifiableList(ranges);
    }

    private record CidrRange(byte[] network, int prefixLength) {

        private static CidrRange parse(String cidr) {
            int separator = cidr.indexOf('/');
            if (separator <= 0 || separator != cidr.lastIndexOf('/')) {
                throw new IllegalArgumentException("TRUSTED_PROXY_CIDRS contains an invalid CIDR.");
            }
            ParsedAddress address = ParsedAddress.parse(cidr.substring(0, separator));
            int prefix;
            try {
                prefix = Integer.parseInt(cidr.substring(separator + 1));
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("TRUSTED_PROXY_CIDRS contains an invalid prefix.", exception);
            }
            if (address == null || prefix < 0 || prefix > address.bytes().length * Byte.SIZE) {
                throw new IllegalArgumentException("TRUSTED_PROXY_CIDRS contains an invalid CIDR.");
            }
            return new CidrRange(address.bytes().clone(), prefix);
        }

        private boolean contains(ParsedAddress address) {
            byte[] candidate = address.bytes();
            if (candidate.length != network.length) {
                return false;
            }
            int wholeBytes = prefixLength / Byte.SIZE;
            int remainingBits = prefixLength % Byte.SIZE;
            for (int index = 0; index < wholeBytes; index++) {
                if (candidate[index] != network[index]) {
                    return false;
                }
            }
            if (remainingBits == 0) {
                return true;
            }
            int mask = 0xFF << (Byte.SIZE - remainingBits);
            return (candidate[wholeBytes] & mask) == (network[wholeBytes] & mask);
        }
    }

    private record ParsedAddress(byte[] bytes, String canonical) {

        private static ParsedAddress parse(String value) {
            if (value == null || value.isEmpty()) {
                return null;
            }
            return value.indexOf(':') >= 0 ? parseIpv6(value) : parseIpv4(value);
        }

        private static ParsedAddress parseIpv4(String value) {
            String[] parts = value.split("\\.", -1);
            if (parts.length != 4) {
                return null;
            }
            byte[] bytes = new byte[4];
            StringBuilder canonical = new StringBuilder();
            for (int index = 0; index < parts.length; index++) {
                String part = parts[index];
                if (part.isEmpty() || part.length() > 3 || !part.chars().allMatch(Character::isDigit)) {
                    return null;
                }
                int number;
                try {
                    number = Integer.parseInt(part);
                } catch (NumberFormatException exception) {
                    return null;
                }
                if (number > 255) {
                    return null;
                }
                bytes[index] = (byte) number;
                if (index > 0) {
                    canonical.append('.');
                }
                canonical.append(number);
            }
            return new ParsedAddress(bytes, canonical.toString());
        }

        private static ParsedAddress parseIpv6(String value) {
            if (value.indexOf('%') >= 0 || value.indexOf('[') >= 0 || value.indexOf(']') >= 0) {
                return null;
            }
            int compression = value.indexOf("::");
            if (compression >= 0 && compression != value.lastIndexOf("::")) {
                return null;
            }

            String leftText = compression < 0 ? value : value.substring(0, compression);
            String rightText = compression < 0 ? "" : value.substring(compression + 2);
            List<Integer> left = parseIpv6Section(leftText, compression < 0);
            List<Integer> right = parseIpv6Section(rightText, true);
            if (left == null || right == null) {
                return null;
            }
            int explicitGroups = left.size() + right.size();
            if ((compression < 0 && explicitGroups != 8) || (compression >= 0 && explicitGroups >= 8)) {
                return null;
            }

            List<Integer> groups = new ArrayList<>(8);
            groups.addAll(left);
            if (compression >= 0) {
                for (int count = explicitGroups; count < 8; count++) {
                    groups.add(0);
                }
            }
            groups.addAll(right);
            if (groups.size() != 8) {
                return null;
            }

            byte[] bytes = new byte[16];
            StringBuilder canonical = new StringBuilder();
            for (int index = 0; index < groups.size(); index++) {
                int group = groups.get(index);
                bytes[index * 2] = (byte) (group >>> 8);
                bytes[index * 2 + 1] = (byte) group;
                if (index > 0) {
                    canonical.append(':');
                }
                canonical.append(Integer.toHexString(group));
            }
            return new ParsedAddress(bytes, canonical.toString());
        }

        private static List<Integer> parseIpv6Section(String section, boolean mayContainIpv4Tail) {
            if (section.isEmpty()) {
                return new ArrayList<>();
            }
            String[] tokens = section.split(":", -1);
            List<Integer> groups = new ArrayList<>(tokens.length);
            for (int index = 0; index < tokens.length; index++) {
                String token = tokens[index];
                if (token.isEmpty()) {
                    return null;
                }
                if (token.indexOf('.') >= 0) {
                    if (!mayContainIpv4Tail || index != tokens.length - 1) {
                        return null;
                    }
                    ParsedAddress ipv4 = parseIpv4(token);
                    if (ipv4 == null) {
                        return null;
                    }
                    byte[] ipv4Bytes = ipv4.bytes();
                    groups.add(((ipv4Bytes[0] & 0xFF) << 8) | (ipv4Bytes[1] & 0xFF));
                    groups.add(((ipv4Bytes[2] & 0xFF) << 8) | (ipv4Bytes[3] & 0xFF));
                    continue;
                }
                if (token.length() > 4 || !token.chars().allMatch(character ->
                        Character.digit(character, 16) >= 0)) {
                    return null;
                }
                groups.add(Integer.parseInt(token, 16));
            }
            return groups;
        }
    }
}
