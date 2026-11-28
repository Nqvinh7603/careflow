package vn.vinhnq.careflow.care;

/**
 * One implementation per channel. The real Zalo ZNS / SMS gateway clients would implement
 * this interface; the demo ships fake senders so it runs without provider accounts.
 */
public interface MessageSender {

    Channel channel();

    /** Throws {@link SendFailedException} when the provider rejects or cannot be reached. */
    void send(OutboxMessage message);

    class SendFailedException extends RuntimeException {
        public SendFailedException(String message) {
            super(message);
        }
    }
}
