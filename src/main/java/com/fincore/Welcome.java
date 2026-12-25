package com.fincore;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Simple smoke-test / greeting REST controller.
 *
 * <p><b>Previous Flow:</b> Reached via {@code GET /greeting}. No frontend or test callers exist
 * in this repository. Because {@code /greeting} is not in {@code SecurityConfig}'s {@code permitAll}
 * list, {@code anyRequest().authenticated()} requires a valid Bearer JWT first.</p>
 *
 * <p><b>Current Responsibility:</b> {@code @RestController} returns a plain-text welcome banner
 * directly in the HTTP response body to confirm the API is running and reachable.</p>
 *
 * <p><b>Next Flow:</b> Returns the greeting string as an HTTP 200 text response to the caller.</p>
 */
@RestController 
public class Welcome {

	/** Handles {@code GET /greeting} and returns a static welcome message. */
	@GetMapping("/greeting")
	public String welcome() {
		
		return "welcome to Fincore - A latest banking edition !!! ";
	}
	
	
}
