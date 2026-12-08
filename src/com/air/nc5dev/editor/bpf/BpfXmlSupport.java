package com.air.nc5dev.editor.bpf;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import org.dom4j.Document;
import org.dom4j.DocumentException;
import org.dom4j.io.SAXReader;

import java.io.IOException;
import java.io.StringReader;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.regex.Pattern;

final class BpfXmlSupport {
    private static final Pattern DECLARATION = Pattern.compile("^<\\?xml\\s+[^?]*\\?>");
    private static final Pattern ENCODING = Pattern.compile("encoding\\s*=\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern TAG = Pattern.compile("<!--[\\s\\S]*?-->|<\\?[\\s\\S]*?\\?>|<component(?=\\s|/?>)(?:[^>'\"]|\"[^\"]*\"|'[^']*')*>");
    private static final Pattern ATTRIBUTE = Pattern.compile("(\\S+?)\\s*=\\s*([\"'])(.*?)\\2", Pattern.DOTALL);

    private BpfXmlSupport() {}

    static BpfLoadResult load(Project project, VirtualFile file) {
        byte[] raw = new byte[0];
        String text = "";
        Image image = null;
        try {
            raw = file.contentsToByteArray();
            image = new Image(raw, file.getCharset());
            text = image.text;
            return new BpfLoadResult(raw, text, image, parse(text));
        } catch (IOException | RuntimeException error) {
            return new BpfLoadResult(raw, text, image, error.getMessage());
        }
    }

    static Document parse(String text) {
        try {
            SAXReader reader = new SAXReader();
            reader.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            reader.setFeature("http://xml.org/sax/features/external-general-entities", false);
            reader.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            Document result = reader.read(new StringReader(text));
            if (!"component".equals(result.getRootElement().getName())) {
                throw new IllegalArgumentException("BPF 根节点必须是 component");
            }
            return result;
        } catch (DocumentException | org.xml.sax.SAXException error) {
            throw new IllegalArgumentException(error.getMessage(), error);
        }
    }

    static String render(Document document) {
        return document.asXML();
    }

    static String withVersion(String xml, long version) {
        var tags = TAG.matcher(xml);
        while (tags.find()) {
            String tag = tags.group();
            if (!tag.startsWith("<component")) continue;
            var attributes = ATTRIBUTE.matcher(tag);
            attributes.region("<component".length(), tag.length());
            while (attributes.find()) {
                if ("version".equals(attributes.group(1))) {
                    return xml.substring(0, tags.start() + attributes.start(3)) + version
                            + xml.substring(tags.start() + attributes.end(3));
                }
            }
            int end = tags.end() - (tag.endsWith("/>") ? 2 : 1);
            return xml.substring(0, end) + " version=\"" + version + "\"" + xml.substring(end);
        }
        throw new IllegalArgumentException("无法定位 BPF 组件版本");
    }

    static final class Image implements BpfContracts.SourceImage {
        private final byte[] raw;
        private final byte[] bom;
        private final Charset charset;
        final String text;

        Image(byte[] raw, Charset fallback) throws CharacterCodingException {
            this.raw = raw.clone();
            int bomLength = 0;
            Charset detected = fallback;
            if (startsWith(raw, 0xef, 0xbb, 0xbf)) {
                detected = StandardCharsets.UTF_8;
                bomLength = 3;
            } else if (startsWith(raw, 0xff, 0xfe) || startsWith(raw, 0x3c, 0)) {
                detected = StandardCharsets.UTF_16LE;
                bomLength = startsWith(raw, 0xff, 0xfe) ? 2 : 0;
            } else if (startsWith(raw, 0xfe, 0xff) || startsWith(raw, 0, 0x3c)) {
                detected = StandardCharsets.UTF_16BE;
                bomLength = startsWith(raw, 0xfe, 0xff) ? 2 : 0;
            } else {
                String prefix = new String(raw, 0, Math.min(raw.length, 512), StandardCharsets.ISO_8859_1);
                var declaration = DECLARATION.matcher(prefix);
                if (declaration.find()) {
                    var encoding = ENCODING.matcher(declaration.group());
                    if (encoding.find()) detected = Charset.forName(encoding.group(1));
                }
            }
            bom = Arrays.copyOf(raw, bomLength);
            charset = detected;
            text = charset.newDecoder().decode(java.nio.ByteBuffer.wrap(raw, bomLength, raw.length - bomLength)).toString();
        }

        String fit(String rendered) {
            var declaration = DECLARATION.matcher(text);
            String header = declaration.find() ? declaration.group() : "";
            String body = DECLARATION.matcher(rendered).replaceFirst("").stripLeading().stripTrailing();
            int start = header.length();
            int bodyStart = start;
            while (bodyStart < text.length() && Character.isWhitespace(text.charAt(bodyStart))) bodyStart++;
            String lineEnd = text.contains("\r\n") ? "\r\n" : text.contains("\r") ? "\r" : "\n";
            body = body.replace("\r\n", "\n").replace("\r", "\n").replace("\n", lineEnd);
            int end = text.length();
            while (end > bodyStart && Character.isWhitespace(text.charAt(end - 1))) end--;
            return text.substring(0, bodyStart) + body + text.substring(end);
        }

        public byte[] raw() { return raw.clone(); }
        public Charset charset() { return charset; }

        public byte[] encode(String value) {
            try {
                var encoded = charset.newEncoder().encode(CharBuffer.wrap(value));
                byte[] result = Arrays.copyOf(bom, bom.length + encoded.remaining());
                encoded.get(result, bom.length, encoded.remaining());
                return result;
            } catch (CharacterCodingException error) {
                throw new IllegalArgumentException("当前 BPF 编码 " + charset.name() + " 无法表示修改后的文字", error);
            }
        }

        private static boolean startsWith(byte[] data, int... prefix) {
            if (data.length < prefix.length) return false;
            for (int i = 0; i < prefix.length; i++) {
                if ((data[i] & 255) != prefix[i]) return false;
            }
            return true;
        }
    }
}
