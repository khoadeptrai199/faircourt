package com.faircourt.auth.signup;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Mails of the public signup (design 7), built like {@code ResetMailSender}: own thread after the database commit, so
 * mail-server time never shows in the answer; a failure is logged by error type only (no address, no code). The
 * address always comes from {@link EmailRules}, so a line break can never reach a header. Plain text, no links.
 */
@Component
public class SignupMailSender {

    private static final Logger log = LoggerFactory.getLogger(SignupMailSender.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final Executor executor;

    @Autowired
    public SignupMailSender(JavaMailSender mailSender, @Value("${faircourt.mail.from}") String from) {
        this(mailSender, from, Executors.newVirtualThreadPerTaskExecutor());
    }

    /** For tests: choose the executor (for example one that runs in the calling thread). */
    public SignupMailSender(JavaMailSender mailSender, String from, Executor executor) {
        this.mailSender = mailSender;
        this.from = from;
        this.executor = executor;
    }

    /** The code mail for an email that has no account. */
    public void sendCode(String to, String code) {
        send(
                to,
                "Your FairCourt code",
                "Your FairCourt code to create an account is " + code
                        + ". It is valid for 10 minutes. If you did not ask for it, ignore this mail.");
    }

    /** The mail for an email that already has an account; it holds no code. */
    public void sendAlreadyHaveAccount(String to) {
        send(
                to,
                "Your FairCourt account",
                "Someone asked to create a FairCourt account with this email address, but you already have one. "
                        + "Sign in with your password, or choose \"Forgot password?\" on the sign-in page. "
                        + "If this was not you, ignore this mail.");
    }

    private void send(String to, String subject, String text) {
        executor.execute(() -> {
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setFrom(from);
                message.setTo(to);
                message.setSubject(subject);
                message.setText(text);
                mailSender.send(message);
            } catch (RuntimeException e) {
                // Never log the address or the text: they hold the code.
                log.error("Could not send a signup mail: {}", e.getClass().getSimpleName());
            }
        });
    }
}
