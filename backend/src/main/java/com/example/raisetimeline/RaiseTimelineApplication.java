package com.example.raisetimeline;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class RaiseTimelineApplication {

  public static void main(String[] args) {
    SpringApplication.run(RaiseTimelineApplication.class, args);
  }
}
