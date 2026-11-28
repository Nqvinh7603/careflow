package vn.vinhnq.careflow.common;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Runs a scheduled job on one instance only. The lock is a PostgreSQL transaction-level
 * advisory lock, so it is released automatically when the caller's transaction ends,
 * even if the instance crashes.
 */
@Component
public class JobLock {

    private final JdbcClient jdbc;

    public JobLock(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Must be called inside a transaction. Returns false when another instance holds the lock. */
    public boolean tryLock(String jobName) {
        return jdbc.sql("SELECT pg_try_advisory_xact_lock(hashtext(:name))")
                .param("name", jobName)
                .query(Boolean.class)
                .single();
    }
}
