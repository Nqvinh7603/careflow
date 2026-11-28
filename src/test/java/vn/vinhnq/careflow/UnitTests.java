package vn.vinhnq.careflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import vn.vinhnq.careflow.common.CareflowProperties;
import vn.vinhnq.careflow.common.Phones;
import vn.vinhnq.careflow.lead.WebhookSignature;

class UnitTests {

    @Test
    void normalizesVietnamesePhones() {
        assertThat(Phones.normalize("+84 912-345-678")).isEqualTo("0912345678");
        assertThat(Phones.normalize("0912345678")).isEqualTo("0912345678");
        assertThatThrownBy(() -> Phones.normalize("091234")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void masksPhones() {
        assertThat(Phones.mask("0912345678")).isEqualTo("091****678");
    }

    @Test
    void signatureMustMatchTheExactBody() {
        var props = new CareflowProperties("secret", 15, null, null, null, false, null, null);
        WebhookSignature signature = new WebhookSignature(props);
        String body = "{\"a\":1}";

        assertThat(signature.isValid(body, signature.sign(body))).isTrue();
        assertThat(signature.isValid(body + " ", signature.sign(body))).isFalse();
        assertThat(signature.isValid(body, null)).isFalse();
    }
}
