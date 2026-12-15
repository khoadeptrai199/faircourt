package com.faircourt.auth.signup;

import com.faircourt.auth.passwordreset.PasswordRules;
import com.faircourt.common.web.ApiException;
import com.faircourt.common.web.ErrorCode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Public signup in two steps (Public signup design 4; OWASP Authentication Cheat Sheet; NIST SP 800-63B Rev 4).
 *
 * <ul>
 *   <li>Ask for a code: always the same outcome for the caller. A new email gets a code mail, an email with an account
 *       gets an "already have an account" mail, over the per-email limit nothing is sent. The same hashing work runs
 *       in every case.
 *   <li>Finish: a right code creates the member profile in player-service first (idempotent), then the account and the
 *       consent records in one local transaction. Every refusal that depends on the email's state is the same 401. No
 *       {@code app_user} row exists before the code was verified.
 * </ul>
 *
 * Codes: 8 digits, 10 minutes, one use, 5 wrong tries, BCrypt-hashed, a newer request cancels older ones; 1 request per
 * 60 seconds and 3 per hour per email (new and existing emails alike), counted in the database.
 */
@Service
public class SignupService {

    private static final Logger log = LoggerFactory.getLogger(SignupService.class);

    static final int CODE_DIGITS = 8;
    static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    static final Duration MIN_GAP = Duration.ofSeconds(60);
    static final Duration HOUR = Duration.ofHours(1);
    static final Duration KEEP_ROWS = Duration.ofHours(24);
    static final int MAX_CODES_PER_HOUR = 3;
    static final int MAX_WRONG_TRIES = 5;

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final SignupMailSender mail;
    private final PlayerClient players;
    private final SignupProperties properties;
    private final SecureRandom random = new SecureRandom();
    /** Same encoder and cost as the real hashes, from a value nobody knows: used when there is nothing real to compare. */
    private final String dummyHash;

    public SignupService(
            JdbcClient jdbc,
            PasswordEncoder passwordEncoder,
            TransactionTemplate tx,
            Clock clock,
            SignupMailSender mail,
            PlayerClient players,
            SignupProperties properties) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.tx = tx;
        this.clock = clock;
        this.mail = mail;
        this.players = players;
        this.properties = properties;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    private record SignupRow(UUID id, String codeHash, OffsetDateTime expiresAt, UUID plannedUserId) {}

    private OffsetDateTime now() {
        return OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private void requireOpen() {
        if (!properties.enabled()) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }

    /** Sends a mail when allowed; returns nothing, so the caller cannot tell the cases apart. */
    public void requestCode(String rawEmail) {
        requireOpen();
        String email = EmailRules.normalize(rawEmail);
        String emailHash = EmailRules.sha256Hex(email);
        String code = String.format("%0" + CODE_DIGITS + "d", random.nextInt((int) Math.pow(10, CODE_DIGITS)));
        // Always hash, whatever happens next, so every case costs about the same time.
        String codeHash = passwordEncoder.encode(code);
        boolean hasAccount = accountExists(email);
        tx.executeWithoutResult(status -> {
            OffsetDateTime now = now();
            // Serializes parallel requests for the same email without needing a row to lock.
            jdbc.sql("SELECT pg_advisory_xact_lock(:key)")
                    .param("key", lockKey(emailHash))
                    .query((rs, rowNum) -> 1)
                    .list();
            jdbc.sql("DELETE FROM signup_request WHERE created_at < :cutoff")
                    .param("cutoff", now.minus(KEEP_ROWS))
                    .update();
            int lastHour = countSince(emailHash, now.minus(HOUR));
            int lastMinute = countSince(emailHash, now.minus(MIN_GAP));
            if (lastHour >= MAX_CODES_PER_HOUR || lastMinute > 0) {
                return;
            }
            jdbc.sql("UPDATE signup_request SET consumed_at = :now WHERE email_hash = :h AND consumed_at IS NULL")
                    .param("now", now)
                    .param("h", emailHash)
                    .update();
            jdbc.sql("""
							INSERT INTO signup_request (id, email_hash, code_hash, created_at, expires_at)
							VALUES (:id, :h, :hash, :created, :expires)""")
                    .param("id", UUID.randomUUID())
                    .param("h", emailHash)
                    .param("hash", hasAccount ? null : codeHash)
                    .param("created", now)
                    .param("expires", now.plus(CODE_LIFETIME))
                    .update();
            if (hasAccount) {
                afterCommit(() -> mail.sendAlreadyHaveAccount(email));
            } else {
                afterCommit(() -> mail.sendCode(email, code));
            }
        });
    }

    private int countSince(String emailHash, OffsetDateTime since) {
        return jdbc.sql("SELECT count(*) FROM signup_request WHERE email_hash = :h AND created_at > :since")
                .param("h", emailHash)
                .param("since", since)
                .query(Integer.class)
                .single();
    }

    private static long lockKey(String emailHash) {
        return Long.parseUnsignedLong(emailHash.substring(0, 16), 16);
    }

    private boolean userExists(UUID id) {
        return jdbc.sql("SELECT count(*) FROM app_user WHERE id = :id")
                        .param("id", id)
                        .query(Integer.class)
                        .single()
                > 0;
    }

    private boolean accountExists(String email) {
        return jdbc.sql("SELECT count(*) FROM app_user WHERE lower(email) = :email")
                        .param("email", email)
                        .query(Integer.class)
                        .single()
                > 0;
    }

    /**
     * Creates the account. Throws 400 / 409 for a bad request (nothing written, no try used), 401 for every bad or
     * unusable code (one identical answer), 503 when player-service does not answer.
     */
    public void complete(
            String rawEmail, String code, String password, String rawDisplayName, List<ConsentAcceptance> consents) {
        requireOpen();
        String email = EmailRules.normalize(rawEmail);
        PasswordRules.validate(email, password);
        String displayName = cleanName(rawDisplayName);
        Set<ConsentPurpose> accepted = checkConsents(consents);
        String emailHash = EmailRules.sha256Hex(email);

        // The same two hashing steps (password, code) run for every request, so the time says nothing about the
        // email. They run outside any lock.
        String passwordHash = passwordEncoder.encode(password);
        Optional<SignupRow> candidate = newestOpen(emailHash);
        boolean hasRealHash = candidate.isPresent() && candidate.get().codeHash() != null;
        boolean matches =
                passwordEncoder.matches(code, hasRealHash ? candidate.get().codeHash() : dummyHash) && hasRealHash;
        if (candidate.isEmpty()) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }
        // A row without a hash (the email already has an account) goes on like a wrong code: same lock, same
        // failed_attempts update, same answer.

        // Transaction A: check the code under a row lock; remember the id the account will get.
        UUID plannedUserId = tx.execute(status -> verifyCode(candidate.get().id(), email, matches));
        if (plannedUserId == null) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }

        // Profile first (idempotent by user id). Nothing that grants access exists yet (design D-3).
        players.findOrCreateMember(plannedUserId, displayName);

        // Transaction B: account, consents, close the code.
        boolean created;
        try {
            created = Boolean.TRUE.equals(tx.execute(status ->
                    createAccount(candidate.get().id(), plannedUserId, email, emailHash, passwordHash, accepted)));
        } catch (DataIntegrityViolationException e) {
            created = false;
        }
        if (!created) {
            // A profile exists whose account will never come: an orphan. One line, ids only (design 4.2). Not an orphan
            // when a parallel finish with the same code created that very account.
            if (!userExists(plannedUserId)) {
                log.warn("signup.orphan_profile userId={}", plannedUserId);
            }
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }
    }

    /** The planned user id when the code is right, otherwise null (the try is counted or the row is closed). */
    private UUID verifyCode(UUID rowId, String email, boolean matches) {
        OffsetDateTime now = now();
        Optional<SignupRow> row = lockOpen(rowId);
        if (row.isEmpty()) {
            return null;
        }
        if (!row.get().expiresAt().isAfter(now)) {
            consume(rowId, now);
            return null;
        }
        if (!matches) {
            int tries = jdbc.sql(
                            "UPDATE signup_request SET failed_attempts = failed_attempts + 1 WHERE id = :id RETURNING failed_attempts")
                    .param("id", rowId)
                    .query(Integer.class)
                    .single();
            if (tries >= MAX_WRONG_TRIES) {
                consume(rowId, now);
            }
            return null;
        }
        if (accountExists(email)) {
            return null;
        }
        UUID planned = row.get().plannedUserId();
        if (planned == null) {
            planned = UUID.randomUUID();
            jdbc.sql("UPDATE signup_request SET planned_user_id = :p WHERE id = :id")
                    .param("p", planned)
                    .param("id", rowId)
                    .update();
        }
        return planned;
    }

    private Boolean createAccount(
            UUID rowId,
            UUID userId,
            String email,
            String emailHash,
            String passwordHash,
            Set<ConsentPurpose> accepted) {
        OffsetDateTime now = now();
        Optional<SignupRow> row = lockOpen(rowId);
        if (row.isEmpty() || !row.get().expiresAt().isAfter(now)) {
            return false;
        }
        jdbc.sql("""
						INSERT INTO app_user (id, email, password_hash, password_changed_at)
						VALUES (:id, :email, :hash, :now)""")
                .param("id", userId)
                .param("email", email)
                .param("hash", passwordHash)
                .param("now", now)
                .update();
        for (ConsentPurpose purpose : accepted) {
            jdbc.sql("""
							INSERT INTO consent_record (id, user_id, purpose, text_version, accepted_at)
							VALUES (:id, :u, :purpose, :version, :now)""")
                    .param("id", UUID.randomUUID())
                    .param("u", userId)
                    .param("purpose", purpose.name())
                    .param("version", ConsentTexts.currentVersion(purpose))
                    .param("now", now)
                    .update();
        }
        jdbc.sql("UPDATE signup_request SET consumed_at = :now WHERE email_hash = :h AND consumed_at IS NULL")
                .param("now", now)
                .param("h", emailHash)
                .update();
        return true;
    }

    /** Every purpose exactly once (400 otherwise); every version the current one (409 otherwise). */
    private static Set<ConsentPurpose> checkConsents(List<ConsentAcceptance> consents) {
        Set<ConsentPurpose> seen = EnumSet.noneOf(ConsentPurpose.class);
        for (ConsentAcceptance consent : consents) {
            ConsentPurpose purpose;
            try {
                purpose = ConsentPurpose.valueOf(consent.purpose());
            } catch (IllegalArgumentException e) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED);
            }
            if (!seen.add(purpose)) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED);
            }
        }
        if (!seen.equals(EnumSet.allOf(ConsentPurpose.class))) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        for (ConsentAcceptance consent : consents) {
            if (!ConsentTexts.currentVersion(ConsentPurpose.valueOf(consent.purpose()))
                    .equals(consent.textVersion())) {
                throw new ApiException(ErrorCode.STATE_CONFLICT);
            }
        }
        return seen;
    }

    /** Trimmed, 1-80 characters, no control characters (same rule as the player-service member name). */
    static String cleanName(String displayName) {
        String name = displayName == null ? "" : displayName.strip();
        if (name.isEmpty()
                || name.codePointCount(0, name.length()) > 80
                || name.chars().anyMatch(Character::isISOControl)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        return name;
    }

    /** The newest code of the email that is not used up or cancelled (read without a lock). */
    private Optional<SignupRow> newestOpen(String emailHash) {
        return jdbc.sql("""
						SELECT id, code_hash, expires_at, planned_user_id FROM signup_request
						WHERE email_hash = :h AND consumed_at IS NULL
						ORDER BY created_at DESC LIMIT 1""").param("h", emailHash).query(SignupService::toRow).optional();
    }

    private Optional<SignupRow> lockOpen(UUID id) {
        return jdbc.sql("""
						SELECT id, code_hash, expires_at, planned_user_id FROM signup_request
						WHERE id = :id AND consumed_at IS NULL FOR UPDATE""").param("id", id).query(SignupService::toRow).optional();
    }

    private static SignupRow toRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new SignupRow(
                rs.getObject("id", UUID.class),
                rs.getString("code_hash"),
                rs.getObject("expires_at", OffsetDateTime.class),
                rs.getObject("planned_user_id", UUID.class));
    }

    private void consume(UUID id, OffsetDateTime now) {
        jdbc.sql("UPDATE signup_request SET consumed_at = :now WHERE id = :id")
                .param("now", now)
                .param("id", id)
                .update();
    }

    private static void afterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
