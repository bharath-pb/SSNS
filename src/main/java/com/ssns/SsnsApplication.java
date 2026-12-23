package com.ssns;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan("com.ssns.config")
public class SsnsApplication {

    public static void main(String[] args) {
        SpringApplication.run(SsnsApplication.class, args);
    }
}
