package com.security.notify;

import com.security.correlation.RestrictionAlert;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Locale;

/** Emails the active administrators when an account is restricted. Never throws to the caller. */
@Component
public class AdminNotifier {

    private static final Logger log = LoggerFactory.getLogger(AdminNotifier.class);

    private final JdbcClient jdbc;
    private final JavaMailSender mail;
    private final String from;

    public AdminNotifier(JdbcClient jdbc, JavaMailSender mail,
                         @Value("${app.mail.from:qss-alerts@localhost}") String from) {
        this.jdbc = jdbc;
        this.mail = mail;
        this.from = from;
    }

    // Runs after the restriction is committed. REQUIRES_NEW: writes in the after-commit phase of
    // the original transaction would otherwise never be committed.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onRestriction(RestrictionAlert alert) {
        try {
            String username = jdbc.sql("SELECT username FROM users WHERE id = :id")
                    .param("id", alert.userId()).query(String.class).single();
            String status = jdbc.sql("SELECT status FROM users WHERE id = :id")
                    .param("id", alert.userId()).query(String.class).single();
            List<String> to = jdbc.sql("""
                    SELECT DISTINCT u.email FROM users u
                    JOIN user_roles ur ON ur.user_id = u.id JOIN roles r ON r.id = ur.role_id
                    WHERE r.name = 'ADMIN' AND u.status = 'ACTIVE' ORDER BY u.email""")
                    .query(String.class).list();
            if (to.isEmpty()) {
                audit(alert.userId(), "EMAIL_SKIPPED", 0, "no active admin");
                return;
            }
            String outcome = "RESTRICTED".equals(status)
                    ? "The account has been restricted until an administrator restores it."
                    : "The account could NOT be restricted because it is the last active administrator.";
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from);
            m.setTo(to.toArray(new String[0]));
            m.setSubject("[QSS] Security alert: " + username + " reached the restrict level");
            m.setText(String.format(Locale.ROOT,
                    "User: %s%nRisk score: %.1f (restrict level)%n%s%n%nReview the alert in the admin dashboard.%n",
                    username, alert.score(), outcome));
            mail.send(m);
            audit(alert.userId(), "EMAIL_SENT", to.size(), "none");
        } catch (RuntimeException ex) {
            log.error("admin notification failed for user {}", alert.userId(), ex);
            try {
                audit(alert.userId(), "EMAIL_FAILED", 0, ex.getClass().getSimpleName());
            } catch (RuntimeException ignored) {
                // nothing more to do; the original request must not fail because of mail
            }
        }
    }

    private void audit(long userId, String action, int recipients, String note) {
        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details)
                VALUES (:u, :a, 'USER', CAST(:tid AS VARCHAR),
                        jsonb_build_object('recipients', CAST(:n AS INTEGER), 'note', CAST(:note AS TEXT)))""")
                .param("u", userId).param("a", action).param("tid", String.valueOf(userId))
                .param("n", recipients).param("note", note).update();
    }
}
