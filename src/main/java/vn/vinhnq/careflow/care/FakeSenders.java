package vn.vinhnq.careflow.care;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import vn.vinhnq.careflow.common.CareflowProperties;
import vn.vinhnq.careflow.common.Phones;
import vn.vinhnq.careflow.zalo.ZnsSender;

/** Message senders. SMS and Zalo OA staff messages are simulated: they log instead of sending. */
@Configuration
class FakeSenders {

    private static final Logger log = LoggerFactory.getLogger(FakeSenders.class);

    /** Real ZNS when an OA access token is configured, otherwise a simulated sender. */
    @Bean
    MessageSender znsSender(CareflowProperties props, RestClient.Builder http) {
        if (props.zalo().live()) {
            return new ZnsSender(http, props.zalo());
        }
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
