package ca.demo.treasury;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the application.
 *
 * @SpringBootApplication turns on component scanning (finds all classes under
 * the package ca.demo.treasury), auto-configuration (DB, web server, JPA, Flyway)
 * and configuration support.
 */
@SpringBootApplication
public class TreasuryApplication {

    /** Standard Java entry method: starts the embedded web server and the Spring container. */
    public static void main(String[] args) {
        SpringApplication.run(TreasuryApplication.class, args);
    }
}
