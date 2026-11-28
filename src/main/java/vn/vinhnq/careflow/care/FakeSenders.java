package vn.vinhnq.careflow.care;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import vn.vinhnq.careflow.common.CareflowProperties;
import vn.vinhnq.careflow.common.Phones;

/** Senders that log instead of calling Zalo or an SMS gateway. */
@Configuration
class FakeSenders {

    private static final Logger log = LoggerFactory.getLogger(FakeSenders.class);

    @Bean
    MessageSender fakeZnsSender(CareflowProperties props) {
        String failSuffix = props.fakeSenders().znsFailSuffix();
        return new MessageSender() {
            public Channel channel() {
                return Channel.ZNS;
            }

            public void send(OutboxMessage m) {
                if (failSuffix != null && !failSuffix.isEmpty() && m.recipient().endsWith(failSuffix)) {
                    throw new SendFailedException("ZNS: phone is not a Zalo user");
                }
                log.info("ZNS -> {} [{}] {}", Phones.mask(m.recipient()), m.template(), m.body());
            }
        };
    }

    @Bean
    MessageSender fakeSmsSender() {
        return new MessageSender() {
            public Channel channel() {
                return Channel.SMS;
            }

            public void send(OutboxMessage m) {
                log.info("SMS -> {} [{}] {}", Phones.mask(m.recipient()), m.template(), m.body());
            }
        };
    }

    @Bean
    MessageSender fakeZaloOaSender() {
        return new MessageSender() {
            public Channel channel() {
                return Channel.ZALO_OA;
            }

            public void send(OutboxMessage m) {
                log.info("Zalo OA -> {} [{}] {}", Phones.mask(m.recipient()), m.template(), m.body());
            }
        };
    }
}
