package io.tacta.springbootbff;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SpringBootBffApplication {

    public static void main(String[] args) {
        SpringApplication.run(SpringBootBffApplication.class, args);
    }

}
