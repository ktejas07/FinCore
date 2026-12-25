package com.fincore;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * FinCore Spring Boot application entry point.
 *
 * <p><b>Previous Flow:</b> Invoked by the JVM / Maven ({@code mvn spring-boot:run}) when starting
 * the server, or bootstrapped during context-load tests ({@code FincoreApplicationTests}).</p>
 *
 * <p><b>Current Responsibility:</b> Starts the Spring Boot application. {@code @SpringBootApplication}
 * enables component scanning under {@code com.fincore}, auto-configuration (Spring MVC, Security,
 * JPA, OAuth2 resource server, validation), and configuration property binding.</p>
 *
 * <p><b>Next Flow:</b> Spring initializes all beans (including {@code SecurityConfig},
 * {@code JwtConfig}, {@code WebConfig}, {@code CorrelationIdFilter}, controllers, services, and
 * repositories) and starts the embedded web server to accept HTTP requests.</p>
 */
@SpringBootApplication
public class FincoreApplication {

	/** Launches the embedded server and Spring application context with any CLI arguments. */
	public static void main(String[] args) {
		SpringApplication.run(FincoreApplication.class, args);
	}

}
