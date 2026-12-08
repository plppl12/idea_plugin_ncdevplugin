package com.air.nc5dev.util;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 源码文件编码识别与回写工具。 <br>
 * NC/BIP 补丁里前端（hotwebs 下的 js）默认 UTF-8，后端（modules 里的 java）默认 GBK，
 * 如果一律按 UTF-8 读写，后端源码的中文会变成乱码并写坏文件。
 * 这里按内容自动识别编码，并按识别出的原编码（含原 BOM）写回。 <br>
 * <br>
 *
 * @author air Email:209308343@qq.com
 */
public final class SourceEncodingUtil {
    /** UTF-8 */
    public static final Charset UTF_8 = StandardCharsets.UTF_8;
    /** GBK 的超集：解码 GBK/GB2312 字节流不会丢字 */
    public static final Charset GBK = Charset.forName("GB18030");

    private static final byte[] BOM_UTF_8 = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final byte[] BOM_UTF_16LE = {(byte) 0xFF, (byte) 0xFE};
    private static final byte[] BOM_UTF_16BE = {(byte) 0xFE, (byte) 0xFF};

    private SourceEncodingUtil() {
    }

    /**
     * 识别结果：文本内容、原编码、原文件 BOM
     */
    public static final class Text {
        private final String text;
        private final Charset charset;
        private final byte[] bom;

        Text(String text, Charset charset, byte[] bom) {
            this.text = text;
            this.charset = charset;
            this.bom = bom;
        }

        public String text() {
            return text;
        }

        public Charset charset() {
            return charset;
        }

        public byte[] bom() {
            return bom;
        }
    }

    /**
     * 读文件并按内容自动识别编码
     */
    public static Text read(File file) throws IOException {
        return decode(Files.readAllBytes(file.toPath()));
    }

    /**
     * 按内容自动识别编码：<br>
     * 1. 有 BOM 就用 BOM 指定的编码（UTF-8 / UTF-16LE / UTF-16BE）；<br>
     * 2. 没有 BOM 时严格校验是否能按 UTF-8 解码，能就是 UTF-8（前端默认）；<br>
     * 3. 否则按 GBK（GB18030 超集）解，覆盖后端默认的 GBK 源码。<br>
     * 纯 ASCII 的两种判定结果字节完全一致，不会写坏文件。
     */
    public static Text decode(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return new Text("", UTF_8, new byte[0]);
        }

        if (startsWith(bytes, BOM_UTF_8)) {
            return new Text(new String(bytes, BOM_UTF_8.length, bytes.length - BOM_UTF_8.length, UTF_8),
                    UTF_8, BOM_UTF_8);
        }
        if (startsWith(bytes, BOM_UTF_16LE)) {
            return new Text(new String(bytes, BOM_UTF_16LE.length, bytes.length - BOM_UTF_16LE.length,
                    StandardCharsets.UTF_16LE), StandardCharsets.UTF_16LE, BOM_UTF_16LE);
        }
        if (startsWith(bytes, BOM_UTF_16BE)) {
            return new Text(new String(bytes, BOM_UTF_16BE.length, bytes.length - BOM_UTF_16BE.length,
                    StandardCharsets.UTF_16BE), StandardCharsets.UTF_16BE, BOM_UTF_16BE);
        }
        if (isValidUtf8(bytes)) {
            return new Text(new String(bytes, UTF_8), UTF_8, new byte[0]);
        }

        return new Text(new String(bytes, GBK), GBK, new byte[0]);
    }

    /**
     * 按识别出的原编码（含原 BOM）把文本编码成字节
     */
    public static byte[] encode(Text origin, String text) {
        Charset charset = (origin == null || origin.charset() == null) ? UTF_8 : origin.charset();
        byte[] bom = (origin == null || origin.bom() == null) ? new byte[0] : origin.bom();
        byte[] body = (text == null ? "" : text).getBytes(charset);
        if (bom.length == 0) {
            return body;
        }

        byte[] all = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, all, 0, bom.length);
        System.arraycopy(body, 0, all, bom.length, body.length);
        return all;
    }

    /**
     * 按识别出的原编码（含原 BOM）写回文件
     */
    public static void write(File file, Text origin, String text) throws IOException {
        Files.write(file.toPath(), encode(origin, text));
    }

    /**
     * 严格判断一段字节是否是合法 UTF-8（不允许替换/忽略错误）
     */
    public static boolean isValidUtf8(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return true;
        }
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
