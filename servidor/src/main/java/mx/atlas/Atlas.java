package mx.atlas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class Atlas {
  public static void main(String[] args) throws Exception {
    if (args.length > 0 && args[0].equals("portadas")) {
      Portadas.ejecutar(args);
      return;
    }
    SpringApplication.run(Atlas.class, args);
  }
}
