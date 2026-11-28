package vn.vinhnq.careflow.common;

/** Normalizes Vietnamese mobile numbers to the 0xxxxxxxxx form used by ZNS and SMS providers. */
public final class Phones {

    private Phones() {
    }

    public static String normalize(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("phone is required");
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.startsWith("84")) {
            digits = "0" + digits.substring(2);
        }
        if (!digits.matches("0\\d{9}")) {
            throw new IllegalArgumentException("invalid Vietnamese phone number: " + raw);
        }
        return digits;
    }

    /** 0901234567 becomes 090****567, for logs and screens that do not need the full number. */
    public static String mask(String phone) {
        if (phone == null || phone.length() < 7) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 3);
    }
}
