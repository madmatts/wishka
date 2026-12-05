package pl.wishka.earlyaccess.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * One-off command (D-40): started with {@code --app.early-access.send-invitations=true} in a short-lived container
 * next to the running backend, it queues the launch invitations and exits. Procedure:
 * {@code docs/early-access-runbook.md}, "Launch day".
 */
@Component
@ConditionalOnBooleanProperty("app.early-access.send-invitations")
public class InvitationCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InvitationCommand.class);

    private final InvitationService invitations;
    private final EarlyAccessProperties properties;
    private final ConfigurableApplicationContext context;

    public InvitationCommand(
            InvitationService invitations, EarlyAccessProperties properties, ConfigurableApplicationContext context) {
        this.invitations = invitations;
        this.properties = properties;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        int exitCode = 0;
        try {
            InvitationService.InvitationRun run =
                    invitations.queueInvitations(properties.dryRun(), properties.allowBeforeLaunch());
            if (properties.dryRun()) {
                log.info(
                        "DRY RUN: {} confirmed addresses would be invited; delivery would take about {} min",
                        run.confirmed(),
                        run.deliveryTime().toMinutes());
            } else {
                log.info(
                        "Queued {} invitations; the running backend delivers them over about {} min",
                        run.queued(),
                        run.deliveryTime().toMinutes());
            }
        } catch (RuntimeException e) {
            log.error("Sending the early-access invitations failed: {}", e.getMessage(), e);
            exitCode = 1;
        }
        int code = exitCode;
        System.exit(SpringApplication.exit(context, () -> code));
    }
}
