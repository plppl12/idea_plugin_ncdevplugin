package com.air.nc5dev.editor.bpf.model;

import java.util.Objects;

/** Stable UI key. Parameters use an allocation token rather than an XML id. */
public final class BpfRef {
    private final BpfNodeKind kind;
    private final String token;
    private final String ownerId;

    /** Creates a key for an id-bearing node. */
    public BpfRef(BpfNodeKind kind, String token, String ownerId) {
        this.kind = kind == null ? BpfNodeKind.UNKNOWN : kind;
        this.token = token == null ? "" : token;
        this.ownerId = ownerId == null ? "" : ownerId;
    }

    public BpfNodeKind kind() {
        return kind;
    }

    public String token() {
        return token;
    }

    public String ownerId() {
        return ownerId;
    }

    /** Returns the canonical kind:token@owner key. */
    public String value() {
        return kind + ":" + token + "@" + ownerId;
    }

    public boolean isRowToken() {
        return token.startsWith("row@");
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof BpfRef)) {
            return false;
        }
        BpfRef ref = (BpfRef) other;
        return kind == ref.kind && token.equals(ref.token) && ownerId.equals(ref.ownerId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, token, ownerId);
    }

    @Override
    public String toString() {
        return value();
    }
}
