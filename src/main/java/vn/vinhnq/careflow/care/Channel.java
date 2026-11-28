package vn.vinhnq.careflow.care;

public enum Channel {
    /** Zalo Notification Service: template message to the customer's phone number. */
    ZNS,
    SMS,
    /** Message from the clinic's Zalo Official Account, used here for staff alerts. */
    ZALO_OA
}
