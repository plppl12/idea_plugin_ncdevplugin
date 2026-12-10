package com.air.nc5dev.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * 与 NC 官方 {@code nc.bs.uap.oid.OidGenerator#nextOid(String, String)} 同格式的稳定 OID。
 *
 * <p>官方 OID = 4 位集团编码 + 2 位数据源 OID 标记 + 14 位 base，共 20 位，
 * base 字符集为 0-9A-Z（官方 OidBaseAlgorithm 在 9 之后直接跳到 A）。
 * 发布脚本需要可重复执行（同一配置生成同一批主键），因此这里用 SHA-256
 * 对业务键做确定性映射，而不是调用运行时 OID 服务。</p>
 *
 * <p>前 4 位保留官方默认集团码 {@code 0001}，避免外部逻辑按集团码做判断；
 * 紧接着用标记位 {@code TS} 和 base 固定前缀 {@code 05} 组成插件签名
 * {@code 0001TS05}，便于在数据库里区分来源。NC 的 OidGenerator 只做
 * group+mark+base 拼接，不解析内容；主键列是 char(20)，因此不影响存储与关联。</p>
 */
public final class NcOidUtil {
    /** 官方集团编码，保持 0001 以兼容按集团码过滤的外部逻辑。 */
    public static final String GROUP = "0001";
    /** 插件标记：TS + base 固定前缀 05，完整前缀为 0001TS05。 */
    private static final String MARK = "TS";
    private static final String BASE_TAG = "05";
    private static final char[] BASE_CODES = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();

    private NcOidUtil() {
    }

    public static String stableOid(String value) {
        return stableOid(GROUP, MARK, value);
    }

    public static String stableOid(String group, String mark, String value) {
        String normalized = value == null ? "" : value.toLowerCase(Locale.ROOT);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(normalized.getBytes(StandardCharsets.UTF_8));
            // base 仍是 14 位，前两位固定 05 作为插件签名，剩 12 位为 SHA-256 映射。
            StringBuilder base = new StringBuilder(14).append(BASE_TAG);
            for (int i = 0; i < 14 - BASE_TAG.length(); i++) {
                base.append(BASE_CODES[(hash[i] & 0xff) % BASE_CODES.length]);
            }
            return sanitize(group, 4, GROUP) + sanitize(mark, 2, MARK) + base;
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 不可用", error);
        }
    }

    private static String sanitize(String value, int length, String fallback) {
        String cleaned = value == null ? "" : value.toUpperCase(Locale.ROOT).replaceAll("[^0-9A-Z]", "");
        if (cleaned.length() < length) {
            cleaned = fallback;
        }
        return cleaned.substring(0, length);
    }
}
