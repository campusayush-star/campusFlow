package com.campusflow.communication;

/** A delivery adapter for one channel. Implementations must be idempotent per notification id. */
public interface ChannelSender {
    String channel();

    /** @return provider message id */
    String send(Outgoing message) throws Exception;

    /** true when this adapter does not reach a real recipient (sandbox / mock). */
    boolean isSandbox();

    record Outgoing(java.util.UUID id, String to, String toName, String subject, String body) {}
}
