package mx.atlas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class Atlas {
  public static void main(String[] args) {
    SpringApplication.run(Atlas.class, args);
  }
}
