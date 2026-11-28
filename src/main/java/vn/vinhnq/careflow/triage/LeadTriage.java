package vn.vinhnq.careflow.triage;

/** Reads what a customer wrote and decides how soon a consultant should call. */
public interface LeadTriage {

    enum Priority { HOT, WARM, COLD }

    /** service is what the customer picked on the form, message is what they typed; both may be null. */
    Result triage(String service, String message);

    record Result(Priority priority, String service, String summary) {
    }
}
