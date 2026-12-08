package com.air.nc5dev.editor.bpf;

import org.dom4j.Document;

/** Result of background loading. The document may be null when parsing failed. */
public final class BpfLoadResult {
    private final byte[] raw;
    private final String text;
    private final BpfContracts.SourceImage sourceImage;
    private final Document document;
    private final String error;

    /** Creates a successful result. */
    public BpfLoadResult(byte[] raw, String text, BpfContracts.SourceImage sourceImage, Document document) {
        this(raw, text, sourceImage, document, null);
    }

    /** Creates a readable failure result. */
    public BpfLoadResult(byte[] raw, String text, BpfContracts.SourceImage sourceImage, String error) {
        this(raw, text, sourceImage, null, error);
    }

    private BpfLoadResult(byte[] raw, String text, BpfContracts.SourceImage sourceImage,
                          Document document, String error) {
        this.raw = raw == null ? new byte[0] : raw.clone();
        this.text = text == null ? "" : text;
        this.sourceImage = sourceImage;
        this.document = document;
        this.error = error;
    }

    public byte[] raw() {
        return raw.clone();
    }

    public String text() {
        return text;
    }

    public BpfContracts.SourceImage sourceImage() {
        return sourceImage;
    }

    public Document document() {
        return document;
    }

    public boolean isOk() {
        return error == null && document != null;
    }

    public String error() {
        return error;
    }
}
