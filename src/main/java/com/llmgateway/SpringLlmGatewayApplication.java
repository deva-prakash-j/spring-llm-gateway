package com.llmgateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan("com.llmgateway.config")
public class SpringLlmGatewayApplication {

	public static void main(String[] args) {
		SpringApplication.run(SpringLlmGatewayApplication.class, args);
	}

}
