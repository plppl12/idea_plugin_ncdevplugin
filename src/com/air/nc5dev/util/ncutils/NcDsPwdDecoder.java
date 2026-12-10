package com.air.nc5dev.util.ncutils;

import cn.hutool.core.util.StrUtil;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * NC/NCC/BIP 数据源密码解码器。
 *
 * <p>对齐 NC 服务端 {@code nc.bs.framework.aes.AESEncode#decrypt} 的完整分支，并补齐高版本（NCC/BIP）
 * 新增的国密对称加密类型。解码结果会做「可读性校验」，避免把解错的二进制乱码当成密码返回。</p>
 *
 * <p>支持的密文类型：</p>
 * <ol>
 *   <li>{@code #} 前缀 + HEX：AES/CBC/PKCS5Padding + key.properties 的 secret_key（NCC 经典格式）</li>
 *   <li>a-p 小写字母：{@code nc.vo.framework.rsa.Encode} 的 DES 编码（16 进制字符 a-p 表示 nibble）</li>
 *   <li>国密对称加密：{@code nc.bs.framework.sec.AESUtil}，AES/CTR/NoPadding + 固定 key/iv</li>
 * </ol>
 *
 * <p>私有 DES key 可通过 NC_HOME/ierp/bin/key.properties 的 {@code encode_key} / {@code des_key} 指定
 * （10 位 long）；也可由调用方显式传入。</p>
 */
public final class NcDsPwdDecoder {

    /** 官方 Encode 默认 DES key。 */
    public static final long DEFAULT_DES_KEY = 1231234234L;

    /** 国密 AESUtil 的默认 key（Base64，解码后作为 AES key）。 */
    private static final String GM_KEY_B64 = "FrGhGijnnGGHAGnhRGHGKDJHgnvhaGHn";
    /** 国密 AESUtil 的默认 IV。 */
    private static final String GM_IV = "db2139561c9fe068";

    private NcDsPwdDecoder() {
    }

    /** 解码结果：明文 + 是否可读。 */
    public static final class Result {
        public final String text;
        public final boolean readable;

        Result(String text, boolean readable) {
            this.text = text;
            this.readable = readable;
        }
    }

    /**
     * 按官方完整链路解码数据源密码，返回第一个「可读」的结果。
     *
     * @param ncHome     NC HOME 路径（用于读取 key.properties）
     * @param cipherText prop.xml 中的密文原文
     * @return 解码后的明文；全部失败或结果不可读时返回 null
     */
    public static String decode(String ncHome, String cipherText) {
        return decode(ncHome, cipherText, null);
    }

    /**
     * 按官方完整链路解码，可指定私有 DES key。
     *
     * @param desKeyOverride 私有 DES key（long 的字符串形式），null 表示从 key.properties 读取/使用默认
     */
    public static String decode(String ncHome, String cipherText, String desKeyOverride) {
        if (StrUtil.isBlank(cipherText)) return cipherText;

        List<String> attempts = new ArrayList<>();

        // 1) # 前缀：AES/CBC（NCC 经典）
        if (cipherText.startsWith("#")) {
            String hex = cipherText.substring(1);
            String secret = readSecretKey(ncHome);
            if (StrUtil.isNotBlank(secret)) {
                try {
                    attempts.add(ncAesCbcDecode(secret, hex));
                } catch (Throwable ignored) {
                }
            }
        }

        // 2) a-p 小写字母：DES（可能多轮编码，如高版本先 AES 再 Encode）
        if (isApCipher(cipherText)) {
            for (long key : desKeyCandidates(ncHome, desKeyOverride)) {
                try {
                    String once = desDecode(cipherText, key);
                    if (once == null) continue;
                    attempts.add(once);
                    // 双层：解一次仍是 a-p 时再解一次（BIP 高版本观察到 64 位密文）
                    if (isApCipher(once)) {
                        attempts.add(desDecode(once, key));
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        // 3) 国密对称加密（BIP 新增类型）
        try {
            attempts.add(gmAesCtrDecode(cipherText));
        } catch (Throwable ignored) {
        }

        // 选择第一个可读结果
        for (String candidate : attempts) {
            if (isReadable(candidate)) return candidate;
        }
        // 全部不可读：若只剩一条非空结果也不返回乱码，交给上层走临时密码
        return null;
    }

    /** 供调用方单独做可读性判断。 */
    public static boolean isPasswordReadable(String text) {
        return isReadable(text);
    }

    // ---------------- DES (nc.vo.framework.rsa.Encode) ----------------

    private static boolean isApCipher(String s) {
        if (StrUtil.isBlank(s)) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 'a' || c > 'p') return false;
        }
        return true;
    }

    /**
     * 复刻 {@code nc.vo.framework.rsa.Encode#decode(String, long)}：
     * a-p 字符两两组成 nibble 还原字节，再用 DES 解密，最后去掉填充。
     */
    private static String desDecode(String cipherText, long key) throws Exception {
        byte[] data = cipherText.getBytes(StandardCharsets.UTF_8);
        int groups = data.length / 16;
        byte[] out = new byte[groups * 8];
        nc.vo.framework.rsa.DES des = new nc.vo.framework.rsa.DES(key);
        for (int g = 0; g < groups; g++) {
            byte[] block = new byte[8];
            for (int j = 0; j < 8; j++) {
                int hi = data[g * 16 + j * 2] - 'a';
                int lo = data[g * 16 + j * 2 + 1] - 'a';
                block[j] = (byte) ((hi << 4) | lo);
            }
            long v = des.bytes2long(block);
            long d = des.decrypt(v);
            byte[] one = new byte[8];
            des.long2bytes(d, one);
            System.arraycopy(one, 0, out, g * 8, 8);
        }
        int len = out.length;
        // 官方 checkEnd：末尾连续出现 0x20(空格) 视为填充；有的实现用 0
        while (len > 0 && (out[len - 1] == 0x20 || out[len - 1] == 0)) len--;
        return new String(out, 0, len, StandardCharsets.UTF_8);
    }

    private static long[] desKeyCandidates(String ncHome, String override) {
        List<Long> keys = new ArrayList<>();
        if (StrUtil.isNotBlank(override)) {
            try {
                keys.add(Long.parseLong(override.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        String fromFile = readDesKey(ncHome);
        if (StrUtil.isNotBlank(fromFile)) {
            try {
                keys.add(Long.parseLong(fromFile.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        if (!keys.contains(DEFAULT_DES_KEY)) keys.add(DEFAULT_DES_KEY);
        long[] arr = new long[keys.size()];
        for (int i = 0; i < keys.size(); i++) arr[i] = keys.get(i);
        return arr;
    }

    // ---------------- AES/CBC (secret_key) ----------------

    private static String ncAesCbcDecode(String secretKeyHex, String dataHex) throws Exception {
        byte[] key = hex(secretKeyHex);
        byte[] data = hex(dataHex);
        byte[] iv = "1234567890123456".getBytes(StandardCharsets.UTF_8);
        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE,
                new javax.crypto.spec.SecretKeySpec(key, "AES"),
                new javax.crypto.spec.IvParameterSpec(iv));
        return new String(cipher.doFinal(data), StandardCharsets.UTF_8);
    }

    // ---------------- 国密 AESUtil (AES/CTR) ----------------

    /**
     * 复刻 {@code nc.bs.framework.sec.AESUtil#decrypt}：
     * key = Base64(keyB64)；data = hex(Base64(data))；AES/CTR/NoPadding + 固定 IV。
     */
    private static String gmAesCtrDecode(String cipherText) throws Exception {
        byte[] key = base64(GM_KEY_B64);
        byte[] data;
        try {
            // AESUtil.decrypt: new String(Base64.decode(data)).toCharArray() -> Hex.decodeHex
            String hexStr = new String(base64(cipherText), StandardCharsets.UTF_8);
            data = hex(hexStr);
        } catch (Throwable e) {
            data = hex(cipherText);
        }
        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/CTR/NoPadding");
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE,
                new javax.crypto.spec.SecretKeySpec(key, "AES"),
                new javax.crypto.spec.IvParameterSpec(GM_IV.getBytes(StandardCharsets.UTF_8)));
        return new String(cipher.doFinal(data), StandardCharsets.UTF_8);
    }

    // ---------------- 配置读取 ----------------

    private static Properties keyProps(String ncHome) {
        Properties p = new Properties();
        if (StrUtil.isBlank(ncHome)) return p;
        File f = new File(ncHome, "ierp" + File.separator + "bin" + File.separator + "key.properties");
        if (!f.isFile()) return p;
        try (FileInputStream in = new FileInputStream(f)) {
            p.load(in);
        } catch (Throwable ignored) {
        }
        return p;
    }

    private static String readSecretKey(String ncHome) {
        return keyProps(ncHome).getProperty("secret_key");
    }

    /** 读取可选私有 DES key（encode_key / des_key）。 */
    public static String readDesKey(String ncHome) {
        Properties p = keyProps(ncHome);
        String v = p.getProperty("encode_key");
        if (StrUtil.isBlank(v)) v = p.getProperty("des_key");
        if (StrUtil.isBlank(v)) v = p.getProperty("password_key");
        return v;
    }

    // ---------------- 工具 ----------------

    private static boolean isReadable(String s) {
        if (StrUtil.isBlank(s)) return false;
        if ("ufnull".equalsIgnoreCase(s.trim())) return true;
        int printable = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            // 官方 Encode.decode 用平台默认字符集把密文字节拼成字符串：
            // 在中文 Windows(GBK) 上会拼出看似正常的汉字，必须按 ASCII 密码字符严格判断，
            // 否则乱码会被当成合法密码显示。替换符/控制字符/非 ASCII 一律视为不可读。
            if (c == '\uFFFD') return false;
            if (c >= 0x20 && c <= 0x7E) printable++;
        }
        return s.length() > 0 && printable * 100 / s.length() >= 95;
    }

    private static byte[] hex(String s) {
        if (s == null || (s.length() & 1) != 0) throw new IllegalArgumentException("bad hex");
        byte[] r = new byte[s.length() / 2];
        for (int i = 0; i < r.length; i++) {
            r[i] = (byte) ((Character.digit(s.charAt(i * 2), 16) << 4)
                    | Character.digit(s.charAt(i * 2 + 1), 16));
        }
        return r;
    }

    private static byte[] base64(String s) {
        return java.util.Base64.getDecoder().decode(s.getBytes(StandardCharsets.UTF_8));
    }
}
