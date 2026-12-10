package com.reif.agenda_api;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AgendaApiApplication {

	public static void main(String[] args) {
		// Os horários são salvos sem fuso (LocalDateTime) no horário de Brasília.
		// O servidor da Azure roda em UTC, então fixamos o fuso para que
		// LocalDateTime.now() (lembretes, horários livres, cancelamento) bata com a agenda.
		TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
		SpringApplication.run(AgendaApiApplication.class, args);
	}

}
