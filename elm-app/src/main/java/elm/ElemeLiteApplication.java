package elm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.web.servlet.ServletComponentScan;

@SpringBootApplication
@EnableScheduling
public class ElemeLiteApplication {

    public static void main(String[] args) {
        SpringApplication.run(ElemeLiteApplication.class, args);
    }
}