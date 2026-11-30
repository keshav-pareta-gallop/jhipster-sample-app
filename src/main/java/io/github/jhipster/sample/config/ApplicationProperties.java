package io.github.jhipster.sample.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Properties specific to Jhipster Sample Application.
 * <p>
 * Properties are configured in the {@code application.yml} file.
 * See {@link tech.jhipster.config.JHipsterProperties} for a good example.
 */
@ConfigurationProperties(prefix = "application", ignoreUnknownFields = false)
public class ApplicationProperties {

    private final Liquibase liquibase = new Liquibase();

    private final Recurring recurring = new Recurring();

    // jhipster-needle-application-properties-property

    public Liquibase getLiquibase() {
        return liquibase;
    }

    public Recurring getRecurring() {
        return recurring;
    }

    // jhipster-needle-application-properties-property-getter

    public static class Liquibase {

        private Boolean asyncStart = true;

        public Boolean getAsyncStart() {
            return asyncStart;
        }

        public void setAsyncStart(Boolean asyncStart) {
            this.asyncStart = asyncStart;
        }
    }

    /**
     * Recurring operations scheduler ({@code application.recurring.*}). Read through {@code @Value} with the same defaults.
     */
    public static class Recurring {

        /** Cron of the daily run. */
        private String cron = "0 5 0 * * *";

        /** Whether a catch-up run happens once when the application is ready. */
        private Boolean runOnStartup = true;

        public String getCron() {
            return cron;
        }

        public void setCron(String cron) {
            this.cron = cron;
        }

        public Boolean getRunOnStartup() {
            return runOnStartup;
        }

        public void setRunOnStartup(Boolean runOnStartup) {
            this.runOnStartup = runOnStartup;
        }
    }

    // jhipster-needle-application-properties-property-class
}
