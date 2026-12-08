package com.alertflow;

import org.springframework.boot.SpringApplication;

public class TestAlertFlowApplication {

	public static void main(String[] args) {
		SpringApplication.from(AlertFlowApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
